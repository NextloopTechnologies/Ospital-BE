package com.nextloop.ospital.leads.internal.web;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Messages follow the class-validator wording of the PoC so error bodies stay identical. */
public record CreateLeadRequest(
    @NotNull(message = "name must be a string")
        @Size(min = 2, message = "name must be longer than or equal to 2 characters")
        @Size(max = 100, message = "name must be shorter than or equal to 100 characters")
        String name,
    @NotNull(message = "hospital must be a string")
        @Size(min = 2, message = "hospital must be longer than or equal to 2 characters")
        @Size(max = 150, message = "hospital must be shorter than or equal to 150 characters")
        String hospital,
    @NotBlank(message = "phone should not be empty")
        @Size(max = 20, message = "phone must be shorter than or equal to 20 characters")
        @Pattern(regexp = "^[+\\d][\\d\\s-]{7,}$", message = "phone must be a valid phone number")
        String phone,
    @Email(message = "email must be an email")
        @Size(max = 150, message = "email must be shorter than or equal to 150 characters")
        String email,
    @Size(max = 80, message = "city must be shorter than or equal to 80 characters") String city,
    @Size(max = 40, message = "volume must be shorter than or equal to 40 characters")
        String volume,
    @Size(max = 2000, message = "message must be shorter than or equal to 2000 characters")
        String message) {

  /** Trims text; empty optional fields count as not provided (the PoC's @Transform rules). */
  public CreateLeadRequest {
    name = trim(name);
    hospital = trim(hospital);
    phone = trim(phone);
    email = blankToNull(email);
    city = blankToNull(city);
    volume = blankToNull(volume);
    message = blankToNull(message);
  }

  private static String trim(String v) {
    return v == null ? null : v.trim();
  }

  private static String blankToNull(String v) {
    String t = trim(v);
    return t == null || t.isEmpty() ? null : t;
  }
}
