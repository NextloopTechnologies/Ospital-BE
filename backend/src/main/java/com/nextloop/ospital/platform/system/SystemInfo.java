package com.nextloop.ospital.platform.system;

import java.time.Instant;

/** Read-only service facts; calling it never changes data. */
public record SystemInfo(String name, String version, Instant databaseTime) {}
