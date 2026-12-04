package com.nextloop.ospital.platform.system;

import java.time.Instant;

/** Public response of the walking-skeleton endpoint. */
public record SystemInfo(String name, String version, Instant databaseTime, long startupEvents) {}
