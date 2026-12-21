package com.nextloop.ospital.hospitals.internal.web;

import jakarta.validation.constraints.Size;

/**
 * Same fields as create, all optional. {@code hospitalId} is accepted and ignored: a patient does
 * not move between hospitals.
 */
public record UpdatePatientRequest(
    String hospitalId,
    @Size(min = 3, message = "name must be longer than or equal to 3 characters") String name,
    Integer age,
    String fileName,
    String url) {}
