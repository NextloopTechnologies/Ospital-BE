package com.nextloop.ospital.leads.internal.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(schema = "leads", name = "lead")
public class Lead {
  @Id private UUID id;
  private String name;
  private String hospital;
  private String phone;
  private String email;
  private String city;
  private String volume;
  private String message;
  private String source;

  @Enumerated(EnumType.STRING)
  private LeadStatus status;

  @Column(name = "created_at")
  private Instant createdAt;

  @Column(name = "updated_at")
  private Instant updatedAt;

  protected Lead() {}

  public Lead(
      String name,
      String hospital,
      String phone,
      String email,
      String city,
      String volume,
      String message) {
    this.id = UUID.randomUUID();
    this.name = name;
    this.hospital = hospital;
    this.phone = phone;
    this.email = email;
    this.city = city;
    this.volume = volume;
    this.message = message;
    this.source = "website";
    this.status = LeadStatus.NEW;
  }

  @PrePersist
  void onCreate() {
    createdAt = Instant.now();
    updatedAt = createdAt;
  }

  @PreUpdate
  void onUpdate() {
    updatedAt = Instant.now();
  }

  public void setStatus(LeadStatus status) {
    this.status = status;
  }

  public UUID getId() {
    return id;
  }

  public String getName() {
    return name;
  }

  public String getHospital() {
    return hospital;
  }

  public String getPhone() {
    return phone;
  }

  public String getEmail() {
    return email;
  }

  public String getCity() {
    return city;
  }

  public String getVolume() {
    return volume;
  }

  public String getMessage() {
    return message;
  }

  public String getSource() {
    return source;
  }

  public LeadStatus getStatus() {
    return status;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }
}
