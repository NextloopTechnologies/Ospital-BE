package com.nextloop.ospital.claims.internal.web;

import com.nextloop.ospital.claims.internal.service.QueryService;
import com.nextloop.ospital.claims.internal.service.QueryService.QueryData;
import com.nextloop.ospital.claims.internal.service.QueryService.QueryResult;
import com.nextloop.ospital.platform.security.AuthenticatedUser;
import jakarta.validation.Valid;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/queries")
class QueryController {
  private final QueryService service;

  QueryController(QueryService service) {
    this.service = service;
  }

  @PostMapping
  @PreAuthorize("hasAuthority('QUERY_CREATE')")
  @ResponseStatus(HttpStatus.CREATED)
  Map<String, Object> create(
      @AuthenticationPrincipal AuthenticatedUser caller,
      @Valid @RequestBody QueryRequests.Create r) {
    return json(
        service.create(
            caller,
            new QueryData(
                r.insuranceRequestId(),
                r.enhancementId(),
                r.notes(),
                r.resolvedRemarks(),
                r.isResolved(),
                EnhancementController.documents(r.documents()))));
  }

  @PatchMapping("/{id}")
  @PreAuthorize("hasAuthority('QUERY_UPDATE')")
  Map<String, Object> update(
      @AuthenticationPrincipal AuthenticatedUser caller,
      @PathVariable String id,
      @Valid @RequestBody QueryRequests.Update r) {
    return json(
        service.update(
            caller,
            id,
            new QueryData(
                null,
                null,
                r.notes(),
                r.resolvedRemarks(),
                r.isResolved(),
                EnhancementController.documents(r.documents()))));
  }

  /** {@code enhancementId} and {@code notes} appear only when set, like the PoC. */
  private static Map<String, Object> json(QueryResult r) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("id", r.query().getId());
    m.put("refNumber", r.refNumber());
    if (r.query().getEnhancementId() != null) {
      m.put("enhancementId", r.query().getEnhancementId());
    }
    String notes = r.query().getNotes();
    if (notes != null && !notes.isEmpty()) {
      m.put("notes", notes);
    }
    if (r.documents() != null) {
      m.put("documents", r.documents().stream().map(EnhancementController::document).toList());
    }
    return m;
  }
}
