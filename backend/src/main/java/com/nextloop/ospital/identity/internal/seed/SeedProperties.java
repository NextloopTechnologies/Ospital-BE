package com.nextloop.ospital.identity.internal.seed;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Local test accounts (HMS_SEED_*). Plain test passwords; they are hashed before they are stored.
 */
@ConfigurationProperties("hms.seed")
public record SeedProperties(
    String superAdminEmail,
    String superAdminPassword,
    String adminEmail,
    String adminPassword,
    String hospitalEmail,
    String hospitalPassword,
    String hospitalName) {}
