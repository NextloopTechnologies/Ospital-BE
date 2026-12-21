package com.nextloop.ospital.claims.internal.web;

import jakarta.validation.constraints.NotNull;

public record AssignClaimRequest(
    @NotNull(message = "assignedTo must be a string") String assignedTo) {}
