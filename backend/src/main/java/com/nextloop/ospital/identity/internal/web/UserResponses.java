package com.nextloop.ospital.identity.internal.web;

import com.nextloop.ospital.identity.internal.service.UserView;
import com.nextloop.ospital.identity.internal.service.UserView.HospitalRef;
import com.nextloop.ospital.platform.security.Role;
import java.util.List;
import java.util.UUID;

/** Response shapes of the user routes (PoC field names). */
final class UserResponses {
  private UserResponses() {}

  /** Create and update. */
  record Basic(
      UUID id,
      String name,
      String email,
      String address,
      String hospitalName,
      List<String> rateListFileNames,
      HospitalRef hospital,
      Role role) {
    static Basic from(UserView v) {
      return new Basic(
          v.id(),
          v.name(),
          v.email(),
          v.address(),
          v.hospitalName(),
          v.rateListFileNames(),
          v.hospital(),
          v.role());
    }
  }

  /** Rows of the list. */
  record Row(
      UUID id,
      String name,
      String email,
      String address,
      String hospitalName,
      List<String> rateListFileNames,
      HospitalRef hospital,
      Role role,
      List<String> rateListUrls) {
    static Row from(UserView v, List<String> urls) {
      return new Row(
          v.id(),
          v.name(),
          v.email(),
          v.address(),
          v.hospitalName(),
          v.rateListFileNames(),
          v.hospital(),
          v.role(),
          urls);
    }
  }

  /** One user by id. */
  record Detail(
      UUID id,
      String name,
      String email,
      String address,
      String hospitalName,
      String profileFileName,
      String profileUrl,
      List<String> rateListFileNames,
      HospitalRef hospital,
      Role role,
      List<String> rateListUrls) {
    static Detail from(UserView v, List<String> urls) {
      return new Detail(
          v.id(),
          v.name(),
          v.email(),
          v.address(),
          v.hospitalName(),
          v.profileFileName(),
          v.profileUrl(),
          v.rateListFileNames(),
          v.hospital(),
          v.role(),
          urls);
    }
  }

  /** What delete returns. */
  record Deleted(
      UUID id,
      String name,
      String email,
      String profileFileName,
      List<String> rateListFileNames,
      Role role) {
    static Deleted from(UserView v) {
      return new Deleted(
          v.id(), v.name(), v.email(), v.profileFileName(), v.rateListFileNames(), v.role());
    }
  }
}
