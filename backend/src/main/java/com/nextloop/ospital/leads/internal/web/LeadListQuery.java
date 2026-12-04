package com.nextloop.ospital.leads.internal.web;

import com.nextloop.ospital.leads.internal.persistence.LeadStatus;
import com.nextloop.ospital.platform.paging.PageQuery;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Sort;

public record LeadListQuery(
    @Min(value = 0, message = "skip must not be less than 0") Integer skip,
    @Min(value = -50, message = "take must not be less than -50")
        @Max(value = 50, message = "take must not be greater than 50")
        Integer take,
    @Pattern(
            regexp = "createdAt|updatedAt|name|hospital|status",
            message =
                "sortBy must be one of the following values: createdAt, updatedAt, name, hospital, status")
        String sortBy,
    @Pattern(
            regexp = "asc|desc",
            message = "sortOrder must be one of the following values: asc, desc")
        String sortOrder,
    LeadStatus status,
    @Size(max = 100, message = "search must be shorter than or equal to 100 characters")
        String search) {

  PageQuery page() {
    Sort.Direction dir = "asc".equals(sortOrder) ? Sort.Direction.ASC : Sort.Direction.DESC;
    return new PageQuery(
        skip == null ? 0 : skip,
        take == null ? PageQuery.DEFAULT_TAKE : take,
        Sort.by(dir, sortBy == null ? "createdAt" : sortBy));
  }
}
