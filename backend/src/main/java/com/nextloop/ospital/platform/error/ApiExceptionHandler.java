package com.nextloop.ospital.platform.error;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import tools.jackson.databind.exc.InvalidFormatException;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.exc.UnrecognizedPropertyException;

/**
 * Maps every failure to the NestJS PoC error body. Unhandled errors return a generic 500 and never
 * the internal message (decision Q8).
 */
@RestControllerAdvice
class ApiExceptionHandler {
  private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

  @ExceptionHandler(ApiException.class)
  ResponseEntity<ErrorBody> apiException(ApiException e) {
    return body(e.status(), e.getMessage(), null);
  }

  @ExceptionHandler(RecordNotFoundException.class)
  ResponseEntity<ErrorBody> notFound(RecordNotFoundException e, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(new ErrorBody(404, e.getMessage(), "NotFoundError", request.getRequestURI()));
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  ResponseEntity<ErrorBody> invalidBody(MethodArgumentNotValidException e) {
    return body(HttpStatus.BAD_REQUEST, fieldMessages(e), null);
  }

  @ExceptionHandler(BindException.class)
  ResponseEntity<ErrorBody> invalidQuery(BindException e) {
    return body(HttpStatus.BAD_REQUEST, fieldMessages(e), null);
  }

  @ExceptionHandler(HandlerMethodValidationException.class)
  ResponseEntity<ErrorBody> invalidParameter(HandlerMethodValidationException e) {
    List<String> messages =
        e.getParameterValidationResults().stream()
            .flatMap(r -> r.getResolvableErrors().stream())
            .map(err -> err.getDefaultMessage())
            .toList();
    return body(HttpStatus.BAD_REQUEST, messages, null);
  }

  @ExceptionHandler(ConstraintViolationException.class)
  ResponseEntity<ErrorBody> constraint(ConstraintViolationException e) {
    return body(
        HttpStatus.BAD_REQUEST,
        e.getConstraintViolations().stream().map(v -> v.getMessage()).sorted().toList(),
        null);
  }

  @ExceptionHandler(MethodArgumentTypeMismatchException.class)
  ResponseEntity<ErrorBody> typeMismatch(MethodArgumentTypeMismatchException e) {
    Class<?> required = e.getRequiredType();
    if (required != null && required.isEnum()) {
      return body(HttpStatus.BAD_REQUEST, List.of(enumMessage(e.getName(), required)), null);
    }
    boolean uuid = required == java.util.UUID.class;
    String message =
        uuid
            ? "Validation failed (uuid is expected)"
            : "Validation failed (" + e.getName() + " has an invalid value)";
    return body(HttpStatus.BAD_REQUEST, message, null);
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  ResponseEntity<ErrorBody> unreadable(HttpMessageNotReadableException e) {
    Throwable cause = e.getCause();
    if (cause instanceof UnrecognizedPropertyException unknown) {
      return body(
          HttpStatus.BAD_REQUEST,
          List.of("property " + unknown.getPropertyName() + " should not exist"),
          null);
    }
    if (cause instanceof InvalidFormatException invalid
        && invalid.getTargetType() != null
        && invalid.getTargetType().isEnum()
        && !invalid.getPath().isEmpty()) {
      String field = invalid.getPath().get(invalid.getPath().size() - 1).getPropertyName();
      String values =
          java.util.Arrays.stream(invalid.getTargetType().getEnumConstants())
              .map(Object::toString)
              .collect(java.util.stream.Collectors.joining(", "));
      return body(
          HttpStatus.BAD_REQUEST,
          List.of(field + " must be one of the following values: " + values),
          null);
    }
    if (cause instanceof MismatchedInputException mismatch
        && mismatch.getTargetType() == String.class
        && !mismatch.getPath().isEmpty()) {
      String field = mismatch.getPath().get(mismatch.getPath().size() - 1).getPropertyName();
      return body(HttpStatus.BAD_REQUEST, List.of(field + " must be a string"), null);
    }
    return body(HttpStatus.BAD_REQUEST, "Bad Request", null);
  }

  @ExceptionHandler(AccessDeniedException.class)
  ResponseEntity<ErrorBody> denied(AccessDeniedException e) {
    return body(HttpStatus.FORBIDDEN, "Access denied: insufficient permission", null);
  }

  @ExceptionHandler(NoResourceFoundException.class)
  ResponseEntity<ErrorBody> noResource(NoResourceFoundException e) {
    return body(
        HttpStatus.NOT_FOUND, "Cannot " + e.getHttpMethod() + " /" + e.getResourcePath(), null);
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<ErrorBody> unexpected(Exception e) {
    // Spring's own client mistakes (wrong method 405, wrong content type 415, missing parameter
    // 400 ...) carry their status; they are not server errors and must not be logged as such.
    if (e instanceof ErrorResponse er) {
      HttpStatus status = HttpStatus.resolve(er.getStatusCode().value());
      String reason = status == null ? "Error" : status.getReasonPhrase();
      String detail = er.getBody().getDetail() == null ? reason : er.getBody().getDetail();
      return ResponseEntity.status(er.getStatusCode())
          .headers(er.getHeaders())
          .body(new ErrorBody(er.getStatusCode().value(), detail, reason, null));
    }
    log.error("Unhandled error", e);
    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
        .body(new ErrorBody(500, "Internal server error", null, null));
  }

  private static List<String> fieldMessages(BindException e) {
    return e.getBindingResult().getAllErrors().stream()
        .map(
            err -> {
              if (err instanceof FieldError f && f.isBindingFailure()) {
                Class<?> target = bindingTarget(f);
                if (target != null && target.isEnum()) {
                  return enumMessage(f.getField(), target);
                }
                return f.getField() + " must be a valid value";
              }
              return err.getDefaultMessage();
            })
        .sorted()
        .toList();
  }

  private static Class<?> bindingTarget(FieldError f) {
    org.springframework.beans.TypeMismatchException mismatch =
        f.unwrap(org.springframework.beans.TypeMismatchException.class);
    return mismatch == null ? null : mismatch.getRequiredType();
  }

  private static String enumMessage(String field, Class<?> enumType) {
    String values =
        java.util.Arrays.stream(enumType.getEnumConstants())
            .map(Object::toString)
            .collect(java.util.stream.Collectors.joining(", "));
    return field + " must be one of the following values: " + values;
  }

  private static ResponseEntity<ErrorBody> body(HttpStatus status, Object message, String path) {
    return ResponseEntity.status(status)
        .body(new ErrorBody(status.value(), message, status.getReasonPhrase(), path));
  }
}
