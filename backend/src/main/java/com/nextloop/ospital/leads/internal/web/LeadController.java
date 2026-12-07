package com.nextloop.ospital.leads.internal.web;

import com.nextloop.ospital.leads.internal.service.LeadService;
import com.nextloop.ospital.leads.internal.service.LeadService.LeadFilter;
import com.nextloop.ospital.leads.internal.service.LeadService.NewLead;
import com.nextloop.ospital.platform.paging.PagedResult;
import jakarta.validation.Valid;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** HTTP layer: validates input, checks permission, calls the service, maps to response records. */
@RestController
@RequestMapping("/v1/leads")
class LeadController {
  private final LeadService service;

  LeadController(LeadService service) {
    this.service = service;
  }

  /**
   * Called server to server by the marketing website: no JWT; LeadKeyInterceptor checks the key.
   */
  @PostMapping
  @io.swagger.v3.oas.annotations.Parameter(
      name = "x-leads-key",
      in = io.swagger.v3.oas.annotations.enums.ParameterIn.HEADER,
      required = true,
      description = "Shared key of the marketing website")
  @ResponseStatus(HttpStatus.CREATED)
  Map<String, UUID> create(@Valid @RequestBody CreateLeadRequest request) {
    NewLead lead =
        new NewLead(
            request.name(),
            request.hospital(),
            request.phone(),
            request.email(),
            request.city(),
            request.volume(),
            request.message());
    return Map.of("id", service.create(lead));
  }

  @GetMapping
  @PreAuthorize("hasAuthority('LEAD_LIST')")
  PagedResult<LeadResponse> list(@Valid LeadListQuery query) {
    var page = service.list(new LeadFilter(query.status(), query.search()), query.page());
    return new PagedResult<>(page.total(), page.data().stream().map(LeadResponse::from).toList());
  }

  @PatchMapping("/{id}")
  @PreAuthorize("hasAuthority('LEAD_UPDATE')")
  LeadResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateLeadStatusRequest request) {
    return LeadResponse.from(service.updateStatus(id, request.status()));
  }
}
