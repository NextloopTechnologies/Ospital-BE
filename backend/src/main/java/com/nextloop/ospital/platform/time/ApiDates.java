package com.nextloop.ospital.platform.time;

import com.nextloop.ospital.platform.error.ValidationException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Dates in requests: a full ISO 8601 instant or offset date-time, or a date alone, which means
 * midnight in India (decision D16, FR-D-03). Anything else is a 400 naming the field.
 */
public final class ApiDates {
  private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
  private static final Pattern DATE_ONLY = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");

  private ApiDates() {}

  /** Null or blank means "not given". */
  public static Instant parseOrNull(String field, String text) {
    if (text == null || text.isBlank()) {
      return null;
    }
    String value = text.trim();
    try {
      if (DATE_ONLY.matcher(value).matches()) {
        return LocalDate.parse(value).atStartOfDay(INDIA).toInstant();
      }
      return OffsetDateTime.parse(value).toInstant();
    } catch (DateTimeParseException e) {
      throw new ValidationException(List.of(field + " must be a valid ISO 8601 date string"));
    }
  }
}
