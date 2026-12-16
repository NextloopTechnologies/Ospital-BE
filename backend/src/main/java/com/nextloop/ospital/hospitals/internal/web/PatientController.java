package com.nextloop.ospital.hospitals.internal.web;

import com.nextloop.ospital.hospitals.internal.service.PatientService;
import com.nextloop.ospital.hospitals.internal.service.PatientService.NewPatient;
import com.nextloop.ospital.hospitals.internal.service.PatientService.PatientChanges;
import com.nextloop.ospital.hospitals.internal.service.PatientService.PatientFilter;
import com.nextloop.ospital.platform.paging.PagedResult;
import com.nextloop.ospital.platform.security.AuthenticatedUser;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/patients")
class PatientController {
  private final PatientService service;

  PatientController(PatientService service) {
    this.service = service;
  }

  @PostMapping
  @PreAuthorize("hasAuthority('PATIENT_CREATE')")
  @ResponseStatus(HttpStatus.CREATED)
  PatientResponses.One create(
      @AuthenticationPrincipal AuthenticatedUser caller,
      @Valid @RequestBody CreatePatientRequest r) {
    return PatientResponses.One.from(
        service.create(
            caller, new NewPatient(r.name(), r.age(), r.fileName(), r.url(), r.hospitalId())));
  }

  @GetMapping("/dropdown")
  @PreAuthorize("hasAuthority('PATIENT_LIST')")
  List<PatientResponses.Dropdown> dropdown(
      @AuthenticationPrincipal AuthenticatedUser caller,
      @RequestParam(required = false) String search,
      @RequestParam(required = false) String hospitalId) {
    return service.dropdown(caller, search, hospitalId).stream()
        .map(PatientResponses.Dropdown::from)
        .toList();
  }

  @GetMapping
  @PreAuthorize("hasAuthority('PATIENT_LIST')")
  PagedResult<PatientResponses.Row> list(
      @AuthenticationPrincipal AuthenticatedUser caller, @Valid PatientListQuery q) {
    var page = service.list(caller, new PatientFilter(q.name(), q.age(), q.hospitalId()), q.page());
    return new PagedResult<>(
        page.total(), page.data().stream().map(PatientResponses.Row::from).toList());
  }

  @GetMapping("/{id}")
  @PreAuthorize("hasAuthority('PATIENT_READ')")
  PatientResponses.One get(
      @AuthenticationPrincipal AuthenticatedUser caller, @PathVariable UUID id) {
    return PatientResponses.One.from(service.get(caller, id));
  }

  @PatchMapping("/{id}")
  @PreAuthorize("hasAuthority('PATIENT_UPDATE')")
  PatientResponses.One update(
      @AuthenticationPrincipal AuthenticatedUser caller,
      @PathVariable UUID id,
      @Valid @RequestBody UpdatePatientRequest r) {
    return PatientResponses.One.from(
        service.update(caller, id, new PatientChanges(r.name(), r.age(), r.fileName(), r.url())));
  }

  @DeleteMapping("/{id}")
  @PreAuthorize("hasAuthority('PATIENT_DELETE')")
  PatientResponses.One delete(
      @AuthenticationPrincipal AuthenticatedUser caller, @PathVariable UUID id) {
    return PatientResponses.One.from(service.delete(caller, id));
  }
}
