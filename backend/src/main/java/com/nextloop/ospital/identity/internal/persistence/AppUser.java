package com.nextloop.ospital.identity.internal.persistence;

import com.nextloop.ospital.platform.persistence.AuditedEntity;
import com.nextloop.ospital.platform.security.Role;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;

/**
 * A login. A HOSPITAL user shares its id with its hospital row and points at it with {@code
 * hospitalId} (V7); a HOSPITAL_MANAGER points at the hospital it works for.
 */
@Entity
@Table(schema = "identity", name = "app_user")
public class AppUser extends AuditedEntity {
  @Column(nullable = false)
  private String email;

  @Column(name = "password_hash", nullable = false)
  private String passwordHash;

  @Column(nullable = false)
  private String name;

  private String address;

  @Column(name = "profile_file_name")
  private String profileFileName;

  @Column(name = "profile_url")
  private String profileUrl;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private Role role;

  @Column(name = "hospital_id")
  private UUID hospitalId;

  protected AppUser() {}

  public AppUser(UUID id, String email, String passwordHash, String name, Role role) {
    super(id);
    this.email = email;
    this.passwordHash = passwordHash;
    this.name = name;
    this.role = role;
  }

  public String getEmail() {
    return email;
  }

  public String getPasswordHash() {
    return passwordHash;
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public String getAddress() {
    return address;
  }

  public void setAddress(String address) {
    this.address = address;
  }

  public String getProfileFileName() {
    return profileFileName;
  }

  public void setProfileFileName(String profileFileName) {
    this.profileFileName = profileFileName;
  }

  public String getProfileUrl() {
    return profileUrl;
  }

  public void setProfileUrl(String profileUrl) {
    this.profileUrl = profileUrl;
  }

  public Role getRole() {
    return role;
  }

  public void setRole(Role role) {
    this.role = role;
  }

  public UUID getHospitalId() {
    return hospitalId;
  }

  public void setHospitalId(UUID hospitalId) {
    this.hospitalId = hospitalId;
  }
}
