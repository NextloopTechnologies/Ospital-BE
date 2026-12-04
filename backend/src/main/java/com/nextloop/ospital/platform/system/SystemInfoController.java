package com.nextloop.ospital.platform.system;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class SystemInfoController {
  private final SystemInfoService service;

  SystemInfoController(SystemInfoService service) {
    this.service = service;
  }

  @GetMapping("/v1/system/info")
  SystemInfo info() {
    return service.describe();
  }
}
