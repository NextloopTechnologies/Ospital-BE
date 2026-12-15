package com.nextloop.ospital.claims.internal.web;

import com.nextloop.ospital.claims.internal.service.DashboardService;
import com.nextloop.ospital.platform.security.AuthenticatedUser;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/dashboard")
class DashboardController {
  private final DashboardService service;

  DashboardController(DashboardService service) {
    this.service = service;
  }

  /**
   * {@code fromDate} and {@code toDate} are required (400 "must be a Date instance" otherwise).
   * {@code hospitalUserId} narrows the admin view to one hospital.
   */
  @GetMapping
  @PreAuthorize("hasAuthority('DASHBOARD_READ')")
  Map<String, Object> read(
      @AuthenticationPrincipal AuthenticatedUser caller,
      @RequestParam(name = "fromDate", required = false) String fromDate,
      @RequestParam(name = "toDate", required = false) String toDate,
      @RequestParam(name = "hospitalUserId", required = false) String hospitalUserId) {
    return service.read(caller, fromDate, toDate, hospitalUserId);
  }
}
