package com.nextloop.ospital.leads.internal.web;

import com.nextloop.ospital.leads.internal.persistence.Lead;
import com.nextloop.ospital.leads.internal.persistence.LeadStatus;
import java.time.Instant;
import java.util.UUID;

public record LeadResponse(
    UUID id,
    String name,
    String hospital,
    String phone,
    String email,
    String city,
    String volume,
    String message,
    String source,
    LeadStatus status,
    Instant createdAt,
    Instant updatedAt) {
  public static LeadResponse from(Lead l) {
    return new LeadResponse(
        l.getId(),
        l.getName(),
        l.getHospital(),
        l.getPhone(),
        l.getEmail(),
        l.getCity(),
        l.getVolume(),
        l.getMessage(),
        l.getSource(),
        l.getStatus(),
        l.getCreatedAt(),
        l.getUpdatedAt());
  }
}
