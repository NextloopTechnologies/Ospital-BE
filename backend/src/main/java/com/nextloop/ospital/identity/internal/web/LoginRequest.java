package com.nextloop.ospital.identity.internal.web;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;

public record LoginRequest(
    @NotNull(message = "email must be an email") @Email(message = "email must be an email")
        String email,
    @NotNull(message = "password must be a string") String password) {}
