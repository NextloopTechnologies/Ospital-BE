package com.nextloop.ospital.hospitals.internal.web;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Messages follow the class-validator wording of the PoC. */
public record CreatePatientRequest(
    String hospitalId,
    @NotNull(message = "name must be a string")
        @Size(min = 3, message = "name must be longer than or equal to 3 characters")
        @NotEmpty(message = "name should not be empty")
        String name,
    @NotNull(message = "age must be an integer number") Integer age,
    String fileName,
    String url) {}
