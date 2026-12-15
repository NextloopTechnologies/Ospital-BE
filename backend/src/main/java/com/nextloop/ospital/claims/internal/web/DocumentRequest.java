package com.nextloop.ospital.claims.internal.web;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * A document in a claim request. Messages start with "~", replaced by the path (documents.0.type).
 */
public record DocumentRequest(
    String id,
    @NotNull(message = "~ must be a string") String fileName,
    @NotNull(
            message =
                "~ must be one of the following values: " + ClaimMessages.DOCUMENT_TYPE_VALUES)
        @Pattern(
            regexp = ClaimMessages.DOCUMENT_TYPE_REGEX,
            message =
                "~ must be one of the following values: " + ClaimMessages.DOCUMENT_TYPE_VALUES)
        String type,
    String remark) {}
