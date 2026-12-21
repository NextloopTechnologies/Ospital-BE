package com.nextloop.ospital.claims.internal.web;

import com.nextloop.ospital.claims.internal.persistence.ClaimDocument;
import com.nextloop.ospital.claims.internal.service.ClaimData;
import com.nextloop.ospital.claims.internal.service.ClaimData.DocumentInput;
import com.nextloop.ospital.claims.internal.service.ClaimService;
import com.nextloop.ospital.claims.internal.service.ClaimService.ClaimSummary;
import com.nextloop.ospital.platform.paging.PagedResult;
import com.nextloop.ospital.platform.security.AuthenticatedUser;
import jakarta.validation.Valid;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/claims")
class ClaimController {
  private final ClaimService service;

  ClaimController(ClaimService service) {
    this.service = service;
  }

  @PostMapping
  @PreAuthorize("hasAuthority('CLAIM_CREATE')")
  @ResponseStatus(HttpStatus.CREATED)
  Map<String, Object> create(
      @AuthenticationPrincipal AuthenticatedUser caller, @Valid @RequestBody CreateClaimRequest r) {
    return summary(service.create(caller, data(r)));
  }

  @GetMapping
  @PreAuthorize("hasAuthority('CLAIM_LIST')")
  PagedResult<Map<String, Object>> list(
      @AuthenticationPrincipal AuthenticatedUser caller, @Valid ClaimListQuery q) {
    return service.list(caller, q.filter(), q.page());
  }

  @GetMapping("/{refNumber}")
  @PreAuthorize("hasAuthority('CLAIM_READ')")
  Map<String, Object> get(
      @AuthenticationPrincipal AuthenticatedUser caller, @PathVariable String refNumber) {
    return service.get(caller, refNumber);
  }

  @PatchMapping("/assign/{refNumber}")
  @PreAuthorize("hasAuthority('CLAIM_ASSIGN')")
  Map<String, Object> assign(
      @AuthenticationPrincipal AuthenticatedUser caller,
      @PathVariable String refNumber,
      @Valid @RequestBody AssignClaimRequest r) {
    return service.assign(caller, refNumber, r.assignedTo());
  }

  @PatchMapping("/{refNumber}")
  @PreAuthorize("hasAuthority('CLAIM_UPDATE')")
  Map<String, Object> update(
      @AuthenticationPrincipal AuthenticatedUser caller,
      @PathVariable String refNumber,
      @Valid @RequestBody UpdateClaimRequest r) {
    return summary(service.update(caller, refNumber, data(r)));
  }

  @DeleteMapping("/{refNumber}")
  @PreAuthorize("hasAuthority('CLAIM_DELETE_DRAFT')")
  Map<String, Object> delete(
      @AuthenticationPrincipal AuthenticatedUser caller, @PathVariable String refNumber) {
    return service.delete(caller, refNumber);
  }

  /** {@code {id, refNumber, doctorName, tpaName, insuranceCompany, documents?}} like the PoC. */
  private static Map<String, Object> summary(ClaimSummary s) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("id", s.claim().getId());
    m.put("refNumber", s.claim().getRefNumber());
    m.put("doctorName", s.claim().getDoctorName());
    m.put("tpaName", s.claim().getTpaName());
    m.put("insuranceCompany", s.claim().getInsuranceCompany());
    if (s.documents() != null) {
      m.put("documents", s.documents().stream().map(ClaimController::document).toList());
    }
    return m;
  }

  private static Map<String, Object> document(ClaimDocument d) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("id", d.getId());
    m.put("insuranceRequestId", d.getClaimId());
    m.put("fileName", d.getFileName());
    m.put("type", d.getType());
    return m;
  }

  private static ClaimData data(CreateClaimRequest r) {
    return new ClaimData(
        r.patientId(),
        r.description(),
        r.isPreAuth(),
        r.doctorName(),
        r.tpaName(),
        r.insuranceCompany(),
        r.status(),
        r.additionalNotes(),
        r.dischargeSummary(),
        r.settlementSummary(),
        r.settlementAmount(),
        r.actualQuotedAmount(),
        r.totalBill(),
        r.totalApproval(),
        r.transactionId(),
        r.tds(),
        r.deduction(),
        r.settlementDate(),
        r.updatedSettlementDate(),
        r.dateOfAdmission(),
        r.dateOfDischarge(),
        r.diagnosis(),
        r.provisionalAmount(),
        r.isBasicClaimUpdate(),
        documents(r.documents()));
  }

  private static ClaimData data(UpdateClaimRequest r) {
    return new ClaimData(
        r.patientId(),
        r.description(),
        r.isPreAuth(),
        r.doctorName(),
        r.tpaName(),
        r.insuranceCompany(),
        r.status(),
        r.additionalNotes(),
        r.dischargeSummary(),
        r.settlementSummary(),
        r.settlementAmount(),
        r.actualQuotedAmount(),
        r.totalBill(),
        r.totalApproval(),
        r.transactionId(),
        r.tds(),
        r.deduction(),
        r.settlementDate(),
        r.updatedSettlementDate(),
        r.dateOfAdmission(),
        r.dateOfDischarge(),
        r.diagnosis(),
        r.provisionalAmount(),
        r.isBasicClaimUpdate(),
        documents(r.documents()));
  }

  private static List<DocumentInput> documents(List<DocumentRequest> in) {
    return in == null
        ? null
        : in.stream()
            .map(d -> new DocumentInput(d.id(), d.fileName(), d.type(), d.remark()))
            .toList();
  }
}
