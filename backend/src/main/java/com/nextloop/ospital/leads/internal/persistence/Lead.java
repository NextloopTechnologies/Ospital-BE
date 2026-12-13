package com.nextloop.ospital.leads.internal.persistence;

import com.nextloop.ospital.platform.persistence.AuditedEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

@Entity
@Table(schema = "leads", name = "lead")
public class Lead extends AuditedEntity {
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

  protected Lead() {}

  public Lead(
      String name,
      String hospital,
      String phone,
      String email,
      String city,
      String volume,
      String message) {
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

  public void setStatus(LeadStatus status) {
    this.status = status;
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
}
