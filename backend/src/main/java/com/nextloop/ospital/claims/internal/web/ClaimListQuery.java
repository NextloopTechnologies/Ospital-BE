package com.nextloop.ospital.claims.internal.web;

import com.nextloop.ospital.claims.internal.persistence.ClaimStatus;
import com.nextloop.ospital.claims.internal.service.ClaimService.ClaimFilter;
import com.nextloop.ospital.platform.error.ValidationException;
import com.nextloop.ospital.platform.paging.PageQuery;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.springframework.data.domain.Sort;

/** Query of GET /claims. {@code status} may be repeated or a comma list. */
public record ClaimListQuery(
    @Min(value = 0, message = "skip must not be less than 0") Integer skip,
    @Min(value = -50, message = "take must not be less than -50")
        @Max(value = 50, message = "take must not be greater than 50")
        Integer take,
    @Pattern(
            regexp =
                "createdAt|updatedAt|refNumber|status|doctorName|insuranceCompany|tpaName|dateOfAdmission|dateOfDischarge|settlementDate",
            message =
                "sortBy must be one of the following values: createdAt, updatedAt, refNumber, status, doctorName, insuranceCompany, tpaName, dateOfAdmission, dateOfDischarge, settlementDate")
        String sortBy,
    @Pattern(
            regexp = "asc|desc",
            message = "sortOrder must be one of the following values: asc, desc")
        String sortOrder,
    String refNumber,
    String doctorName,
    String insuranceCompany,
    String tpaName,
    String assigneeName,
    String patientName,
    String hospitalName,
    List<String> status,
    String createdFrom,
    String createdTo) {

  PageQuery page() {
    Sort.Direction dir = "asc".equals(sortOrder) ? Sort.Direction.ASC : Sort.Direction.DESC;
    return new PageQuery(
        skip == null ? 0 : skip,
        take == null ? PageQuery.DEFAULT_TAKE : take,
        Sort.by(dir, sortBy == null ? "createdAt" : sortBy));
  }

  ClaimFilter filter() {
    return new ClaimFilter(
        refNumber,
        doctorName,
        insuranceCompany,
        tpaName,
        assigneeName,
        patientName,
        hospitalName,
        statuses(),
        createdFrom,
        createdTo);
  }

  private List<ClaimStatus> statuses() {
    if (status == null) {
      return List.of();
    }
    List<ClaimStatus> result = new ArrayList<>();
    for (String value : status) {
      for (String part : value.split(",")) {
        String name = part.trim();
        if (name.isEmpty()) {
          continue;
        }
        try {
          result.add(ClaimStatus.valueOf(name));
        } catch (IllegalArgumentException e) {
          throw new ValidationException(
              List.of(
                  "each value in status must be one of the following values: "
                      + String.join(
                          ", ", Arrays.stream(ClaimStatus.values()).map(Enum::name).toList())));
        }
      }
    }
    return result;
  }
}
