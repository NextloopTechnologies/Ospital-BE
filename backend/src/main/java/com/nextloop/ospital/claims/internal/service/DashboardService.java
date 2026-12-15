package com.nextloop.ospital.claims.internal.service;

import com.nextloop.ospital.hospitals.HospitalApi;
import com.nextloop.ospital.hospitals.PatientApi;
import com.nextloop.ospital.platform.error.ApiException;
import com.nextloop.ospital.platform.error.ValidationException;
import com.nextloop.ospital.platform.security.AuthenticatedUser;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The dashboard numbers (PoC route 34): one variant for admins and one for hospital users. The
 * formulas are the PoC's, including two-decimal text percentages and "0.00" when nothing matches.
 */
@Service
public class DashboardService {
  private static final UUID NO_HOSPITAL = new UUID(0, 0);

  private final JdbcClient jdbc;
  private final PatientApi patients;
  private final HospitalApi hospitals;

  DashboardService(JdbcClient jdbc, PatientApi patients, HospitalApi hospitals) {
    this.jdbc = jdbc;
    this.patients = patients;
    this.hospitals = hospitals;
  }

  @Transactional(readOnly = true)
  public Map<String, Object> read(
      AuthenticatedUser caller, String fromDate, String toDate, String hospitalUserId) {
    Instant from = parseDate(fromDate);
    Instant to = parseDate(toDate);
    if (from == null || to == null) {
      throw new ValidationException(
          List.of("fromDate must be a Date instance", "toDate must be a Date instance"));
    }
    return switch (caller.role()) {
      case SUPER_ADMIN, ADMIN -> admin(from, to, hospitalUserId);
      case HOSPITAL_MANAGER -> {
        if (caller.hospitalId() == null) {
          throw ApiException.badRequest("Invalid HospitalID!");
        }
        yield hospital(caller.hospitalId(), from, to);
      }
      case HOSPITAL -> hospital(caller.id(), from, to);
    };
  }

  private Map<String, Object> admin(Instant from, Instant to, String hospitalFilter) {
    UUID hospital =
        hospitalFilter == null || hospitalFilter.isEmpty() ? null : uuidOrNone(hospitalFilter);
    Counts c = counts(hospital, from, to);
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("monthlyClaims", c.total);
    m.put("totalSettlements", c.settled);
    m.put("totalPatients", patients.countCreatedBetween(hospital, from, to));
    m.put("percentageSettled", percent(c.total, c.settled));
    m.put("percentageEnhancement", percent(c.total, c.enhancement));
    m.put("percentagePending", percent(c.total, c.pending));
    // hospitals added in the N months before toDate (cumulative, not per period)
    m.put("threeMonths", hospitals.countCreatedBetween(monthsBefore(to, 3), to));
    m.put("sixMonths", hospitals.countCreatedBetween(monthsBefore(to, 6), to));
    m.put("nineMonths", hospitals.countCreatedBetween(monthsBefore(to, 9), to));
    m.put("oneYear", hospitals.countCreatedBetween(monthsBefore(to, 12), to));
    return m;
  }

  private Map<String, Object> hospital(UUID hospital, Instant from, Instant to) {
    Counts c = counts(hospital, from, to);
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("activeClaims", c.active);
    m.put("totalPatients", patients.countCreatedBetween(hospital, from, to));
    m.put("averageSettlementPercentage", averageSettlementPercentage(hospital, from, to));
    m.put("percentageSettled", percent(c.total, c.settled));
    m.put("percentageEnhancement", percent(c.total, c.enhancement));
    m.put("percentagePending", percent(c.total, c.pending));
    m.put("totalClaims", c.total);
    m.put("claimsByTPA", grouped("tpa_name", hospital, from, to));
    m.put("claimsByInsuranceCompany", grouped("insurance_company", hospital, from, to));
    return m;
  }

  private record Counts(long total, long settled, long enhancement, long pending, long active) {}

  private Counts counts(UUID hospital, Instant from, Instant to) {
    return jdbc.sql(
            "select count(*) as total,"
                + " count(*) filter (where status = 'SETTLED') as settled,"
                + " count(*) filter (where status = 'ENHANCEMENT') as enhancement,"
                + " count(*) filter (where status = 'PENDING') as pending,"
                + " count(*) filter (where status not in ('DRAFT', 'DENIED', 'SETTLED')) as active"
                + " from claims.claim where created_at between :from and :to"
                + " and (cast(:hospital as uuid) is null or hospital_id = cast(:hospital as uuid))")
        .param("from", java.sql.Timestamp.from(from))
        .param("to", java.sql.Timestamp.from(to))
        .param("hospital", hospital)
        .query(
            (rs, i) ->
                new Counts(
                    rs.getLong("total"),
                    rs.getLong("settled"),
                    rs.getLong("enhancement"),
                    rs.getLong("pending"),
                    rs.getLong("active")))
        .single();
  }

  /** Claims of the hospital in range, counted by one text column ({@code name}, {@code count}). */
  private List<Map<String, Object>> grouped(
      String column, UUID hospital, Instant from, Instant to) {
    return jdbc.sql(
            "select "
                + column
                + " as name, count(*) as count from claims.claim"
                + " where created_at between :from and :to and hospital_id = :hospital"
                + " group by "
                + column
                + " order by count(*) desc, "
                + column)
        .param("from", java.sql.Timestamp.from(from))
        .param("to", java.sql.Timestamp.from(to))
        .param("hospital", hospital)
        .query(
            (rs, i) -> {
              Map<String, Object> row = new LinkedHashMap<>();
              row.put("name", rs.getString("name"));
              row.put("count", rs.getLong("count"));
              return row;
            })
        .list();
  }

  /** Average of settlement / quoted amount in percent over settled claims with both amounts. */
  private String averageSettlementPercentage(UUID hospital, Instant from, Instant to) {
    BigDecimal average =
        jdbc.sql(
                "select avg(settlement_amount / actual_quoted_amount * 100) from claims.claim"
                    + " where created_at between :from and :to and hospital_id = :hospital"
                    + " and status = 'SETTLED' and settlement_amount is not null"
                    + " and actual_quoted_amount is not null and actual_quoted_amount <> 0")
            .param("from", java.sql.Timestamp.from(from))
            .param("to", java.sql.Timestamp.from(to))
            .param("hospital", hospital)
            .query(BigDecimal.class)
            .optional()
            .orElse(null);
    return average == null ? "0.00" : average.setScale(2, RoundingMode.HALF_UP).toPlainString();
  }

  /**
   * Share of {@code count} in {@code total} as text with two decimals; "0.00" when there are none.
   */
  static String percent(long total, long count) {
    if (total <= 0) {
      return "0.00";
    }
    // the PoC computes (count / total * 100).toFixed(2) in floating point; this is the same value
    return new BigDecimal((double) count / total * 100)
        .setScale(2, RoundingMode.HALF_UP)
        .toPlainString();
  }

  /**
   * Like JavaScript's {@code date.setMonth(month - n)}: a day that does not exist in the target
   * month rolls into the next one (31 March minus one month is 3 March).
   */
  static Instant monthsBefore(Instant date, int months) {
    ZonedDateTime z = date.atZone(ZoneOffset.UTC);
    return z.withDayOfMonth(1).minusMonths(months).plusDays(z.getDayOfMonth() - 1L).toInstant();
  }

  /**
   * What {@code new Date(text)} accepts here: a date, a date-time (UTC) or a date-time with offset.
   */
  static Instant parseDate(String text) {
    if (text == null || text.isBlank()) {
      return null;
    }
    String value = text.trim();
    try {
      if (value.matches("\\d{4}-\\d{2}-\\d{2}")) {
        return LocalDate.parse(value).atStartOfDay(ZoneOffset.UTC).toInstant();
      }
      if (value.matches(".*([zZ]|[+-]\\d{2}:?\\d{2})$")) {
        return OffsetDateTime.parse(value).toInstant();
      }
      return LocalDateTime.parse(value).toInstant(ZoneOffset.UTC);
    } catch (DateTimeParseException e) {
      return null;
    }
  }

  private static UUID uuidOrNone(String text) {
    try {
      return UUID.fromString(text);
    } catch (IllegalArgumentException e) {
      return NO_HOSPITAL;
    }
  }
}
