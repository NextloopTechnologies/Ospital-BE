/**
 * Shared kernel: error handling, paging, security chain, request id, JSON settings. It holds only
 * technical, business-neutral code that every module may use, and it never depends on a business
 * module. Declared OPEN so that modules may use its sub-packages (see ADR-018).
 */
@ApplicationModule(type = ApplicationModule.Type.OPEN, displayName = "Platform (shared kernel)")
package com.nextloop.ospital.platform;

import org.springframework.modulith.ApplicationModule;
