package com.nextloop.ospital.identity.internal.web;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Same fields as create, all optional. {@code email} and {@code password} are accepted and ignored
 * (the PoC cannot change them; password change is on the extras list, decision Q7).
 */
public record UpdateUserRequest(
    String hospitalId,
    String name,
    @Email(message = "email must be an email") String email,
    @Size(min = 6, message = "password must be longer than or equal to 6 characters")
        String password,
    String hospitalName,
    String profileFileName,
    String profileUrl,
    String address,
    List<String> rateListFileNames,
    @Pattern(regexp = RoleMessages.ANY_ROLE_REGEX, message = RoleMessages.ANY_ROLE)
        @Pattern(regexp = RoleMessages.CREATABLE_ROLE_REGEX, message = RoleMessages.NO_SUPER_ADMIN)
        String role) {

  @JsonIgnore
  @AssertTrue(message = "hospitalId must be provided if role is HOSPITAL_MANAGER")
  public boolean isHospitalIdGivenForManager() {
    return !"HOSPITAL_MANAGER".equals(role) || hospitalId != null;
  }

  @JsonIgnore
  @AssertTrue(message = "rateListFileNames must be an array")
  public boolean isRateListGivenForHospital() {
    return !"HOSPITAL".equals(role) || rateListFileNames != null;
  }

  @JsonIgnore
  @AssertTrue(message = "Each file name must be a string")
  public boolean isRateListEntriesGivenForHospital() {
    return !"HOSPITAL".equals(role)
        || (rateListFileNames != null
            && rateListFileNames.stream().noneMatch(java.util.Objects::isNull));
  }
}
