package com.nextloop.ospital.hospitals.internal.web;

import com.nextloop.ospital.hospitals.internal.persistence.Patient;
import com.nextloop.ospital.hospitals.internal.service.PatientService.DropdownPatient;
import com.nextloop.ospital.hospitals.internal.service.PatientService.PatientRow;
import java.time.Instant;
import java.util.UUID;

/**
 * Response shapes of the patient routes (PoC field names; the hospital is {@code hospitalUserId}).
 */
final class PatientResponses {
  private PatientResponses() {}

  record One(
      UUID id,
      String name,
      int age,
      String url,
      String fileName,
      UUID hospitalUserId,
      Instant createdAt) {
    static One from(Patient p) {
      return new One(
          p.getId(),
          p.getName(),
          p.getAge(),
          p.getUrl(),
          p.getFileName(),
          p.getHospitalId(),
          p.getCreatedAt());
    }
  }

  record Row(
      UUID id,
      String name,
      int age,
      String url,
      String fileName,
      UUID hospitalUserId,
      Instant createdAt,
      long claimCount,
      String singleClaimRefNumber,
      boolean isClaimStatusDraft) {
    static Row from(PatientRow r) {
      Patient p = r.patient();
      return new Row(
          p.getId(),
          p.getName(),
          p.getAge(),
          p.getUrl(),
          p.getFileName(),
          p.getHospitalId(),
          p.getCreatedAt(),
          r.claimCount(),
          r.singleClaimRefNumber(),
          r.claimIsDraft());
    }
  }

  record HospitalName(String name) {}

  record Dropdown(UUID id, String name, HospitalName hospital) {
    static Dropdown from(DropdownPatient d) {
      return new Dropdown(
          d.id(), d.name(), d.hospitalName() == null ? null : new HospitalName(d.hospitalName()));
    }
  }
}
