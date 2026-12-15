package com.nextloop.ospital.hospitals.internal.persistence;

import com.nextloop.ospital.platform.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(schema = "hospitals", name = "patient")
public class Patient extends BaseEntity {
  @Column(nullable = false)
  private String name;

  @Column(nullable = false)
  private int age;

  private String url;

  @Column(name = "file_name")
  private String fileName;

  @Column(name = "hospital_id")
  private UUID hospitalId;

  @Column(name = "created_at", updatable = false)
  private Instant createdAt;

  protected Patient() {}

  public Patient(String name, int age, String url, String fileName, UUID hospitalId) {
    this.name = name;
    this.age = age;
    this.url = url;
    this.fileName = fileName;
    this.hospitalId = hospitalId;
  }

  @PrePersist
  void onCreate() {
    createdAt = Instant.now();
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public int getAge() {
    return age;
  }

  public void setAge(int age) {
    this.age = age;
  }

  public String getUrl() {
    return url;
  }

  public void setUrl(String url) {
    this.url = url;
  }

  public String getFileName() {
    return fileName;
  }

  public void setFileName(String fileName) {
    this.fileName = fileName;
  }

  public UUID getHospitalId() {
    return hospitalId;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
