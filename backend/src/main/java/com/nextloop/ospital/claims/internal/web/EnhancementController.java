package com.nextloop.ospital.claims.internal.web;

import com.nextloop.ospital.claims.internal.persistence.ClaimDocument;
import com.nextloop.ospital.claims.internal.service.ClaimData.DocumentInput;
import com.nextloop.ospital.claims.internal.service.EnhancementService;
import com.nextloop.ospital.claims.internal.service.EnhancementService.EnhancementData;
import com.nextloop.ospital.claims.internal.service.EnhancementService.EnhancementResult;
import com.nextloop.ospital.platform.security.AuthenticatedUser;
import jakarta.validation.Valid;
import java.util.LinkedHashMap;
import java.util.List;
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
@RequestMapping("/v1/enhancements")
class EnhancementController {
  private final EnhancementService service;

  EnhancementController(EnhancementService service) {
    this.service = service;
  }

  @PostMapping
  @PreAuthorize("hasAuthority('ENHANCEMENT_CREATE')")
  @ResponseStatus(HttpStatus.CREATED)
  Map<String, Object> create(
      @AuthenticationPrincipal AuthenticatedUser caller,
      @Valid @RequestBody EnhancementRequests.Create r) {
    return json(
        service.create(
            caller,
            new EnhancementData(
                r.insuranceRequestId(),
                r.numberOfDays(),
                r.doctorName(),
                r.notes(),
                r.status(),
                r.dischargeSummary(),
                r.settlementSummary(),
                documents(r.documents()))));
  }

  @PatchMapping("/{id}")
  @PreAuthorize("hasAuthority('ENHANCEMENT_UPDATE')")
  Map<String, Object> update(
      @AuthenticationPrincipal AuthenticatedUser caller,
      @PathVariable String id,
      @Valid @RequestBody EnhancementRequests.Update r) {
    return json(
        service.update(
            caller,
            id,
            new EnhancementData(
                null,
                r.numberOfDays(),
                r.doctorName(),
                r.notes(),
                r.status(),
                r.dischargeSummary(),
                r.settlementSummary(),
                documents(r.documents()))));
  }

  /** The PoC answer, including its spelling of {@code numberofDays}; notes only when not empty. */
  private static Map<String, Object> json(EnhancementResult r) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("id", r.enhancement().getId());
    m.put("refNumber", r.refNumber());
    m.put("numberofDays", r.enhancement().getNumberOfDays());
    m.put("status", r.enhancement().getStatus());
    String notes = r.enhancement().getNotes();
    if (notes != null && !notes.isEmpty()) {
      m.put("notes", notes);
    }
    if (r.documents() != null) {
      m.put("documents", r.documents().stream().map(EnhancementController::document).toList());
    }
    return m;
  }

  static Map<String, Object> document(ClaimDocument d) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("id", d.getId());
    m.put("insuranceRequestId", d.getClaimId());
    m.put("enhancementId", d.getEnhancementId());
    m.put("fileName", d.getFileName());
    m.put("type", d.getType());
    return m;
  }

  static List<DocumentInput> documents(List<DocumentRequest> in) {
    return in == null
        ? null
        : in.stream()
            .map(d -> new DocumentInput(d.id(), d.fileName(), d.type(), d.remark()))
            .toList();
  }
}
