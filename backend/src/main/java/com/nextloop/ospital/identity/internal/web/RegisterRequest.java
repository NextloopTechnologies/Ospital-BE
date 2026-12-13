package com.nextloop.ospital.identity.internal.web;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
    @NotNull(message = "email must be an email") @Email(message = "email must be an email")
        String email,
    @NotNull(message = "password must be a string")
        @Size(min = 6, message = "password must be longer than or equal to 6 characters")
        String password,
    @NotNull(message = "name must be a string") String name,
    @NotNull(message = RoleMessages.ANY_ROLE)
        @Pattern(regexp = RoleMessages.ANY_ROLE_REGEX, message = RoleMessages.ANY_ROLE)
        @Pattern(regexp = RoleMessages.CREATABLE_ROLE_REGEX, message = RoleMessages.NO_SUPER_ADMIN)
        String role) {}
