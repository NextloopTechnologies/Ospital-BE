package com.nextloop.ospital.leads.internal.intake;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Environment variable {@code LEADS_API_KEY} (see application.yml). */
@ConfigurationProperties("hms.leads")
public record LeadsProperties(String apiKey) {}
