package com.nextloop.ospital.identity.internal.web;

import com.nextloop.ospital.platform.paging.PageQuery;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import org.springframework.data.domain.Sort;

public record UserListQuery(
    @Min(value = 0, message = "skip must not be less than 0") Integer skip,
    @Min(value = -50, message = "take must not be less than -50")
        @Max(value = 50, message = "take must not be greater than 50")
        Integer take,
    @Pattern(
            regexp = "createdAt|updatedAt|name|email|role|address",
            message =
                "sortBy must be one of the following values: createdAt, updatedAt, name, email, role, address")
        String sortBy,
    @Pattern(
            regexp = "asc|desc",
            message = "sortOrder must be one of the following values: asc, desc")
        String sortOrder,
    String name,
    String email,
    @Pattern(regexp = RoleMessages.CREATABLE_ROLE_REGEX, message = RoleMessages.NO_SUPER_ADMIN)
        String role) {

  PageQuery page() {
    Sort.Direction dir = "asc".equals(sortOrder) ? Sort.Direction.ASC : Sort.Direction.DESC;
    return new PageQuery(
        skip == null ? 0 : skip,
        take == null ? PageQuery.DEFAULT_TAKE : take,
        Sort.by(dir, sortBy == null ? "createdAt" : sortBy));
  }
}
