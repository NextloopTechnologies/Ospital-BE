package com.nextloop.ospital.identity.internal.service;

import com.nextloop.ospital.platform.security.Role;
import java.util.List;
import java.util.UUID;

/**
 * A user as the API shows it: the login plus the hospital data that belongs to it. For a HOSPITAL
 * user the name and rate list come from the hospital; for a manager {@code hospital} is the
 * hospital it works for.
 */
public record UserView(
    UUID id,
    String name,
    String email,
    String address,
    String hospitalName,
    String profileFileName,
    String profileUrl,
    List<String> rateListFileNames,
    HospitalRef hospital,
    Role role) {
  public record HospitalRef(UUID id, String name) {}
}
