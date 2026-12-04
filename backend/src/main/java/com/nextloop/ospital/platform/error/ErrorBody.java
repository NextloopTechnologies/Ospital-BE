package com.nextloop.ospital.platform.error;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Error body of the NestJS PoC: {@code statusCode}, {@code message} (text or list of texts), {@code
 * error} (reason phrase) and, for "record not found" only, {@code path}.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorBody(int statusCode, Object message, String error, String path) {}
