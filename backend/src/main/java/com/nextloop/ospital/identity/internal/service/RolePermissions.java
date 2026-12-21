package com.nextloop.ospital.identity.internal.service;

import com.nextloop.ospital.platform.security.Role;
import java.util.Set;

/** Which permissions each role has: the PoC's role-permissions table, unchanged. */
public final class RolePermissions {
  private RolePermissions() {}

  private static final Set<String> SUPER_ADMIN =
      Set.of(
          "COMMENT_MARK_CLAIM_READ",
          "USER_CREATE",
          "USER_READ",
          "USER_LIST",
          "USER_DROPDOWN_LIST",
          "USER_UPDATE",
          "USER_DELETE",
          "PATIENT_CREATE",
          "PATIENT_READ",
          "PATIENT_LIST",
          "PATIENT_DROPDOWN_LIST",
          "PATIENT_UPDATE",
          "PATIENT_DELETE",
          "CLAIM_CREATE",
          "CLAIM_READ",
          "CLAIM_LIST",
          "CLAIM_UPDATE",
          "CLAIM_ASSIGN",
          "CLAIM_DELETE_DRAFT",
          "FILE_SINGLE_UPLOAD",
          "FILE_BULK_UPLOAD",
          "COMMENT_CREATE",
          "COMMENT_LIST",
          "COMMENT_MARK_READ",
          "COMMENT_MANAGER_LIST",
          "COMMENT_MANAGER_CHAT_UNREAD_COUNT",
          "DASHBOARD_READ",
          "ENHANCEMENT_CREATE",
          "ENHANCEMENT_UPDATE",
          "QUERY_CREATE",
          "QUERY_UPDATE",
          "NOTIFICATION_READ_LIST",
          "NOTIFICATION_MARK_READ",
          "LEAD_LIST",
          "LEAD_UPDATE");

  private static final Set<String> ADMIN =
      Set.of(
          "COMMENT_MARK_CLAIM_READ",
          "USER_CREATE",
          "USER_READ",
          "USER_LIST",
          "USER_DROPDOWN_LIST",
          "USER_UPDATE",
          "USER_DELETE",
          "PATIENT_CREATE",
          "PATIENT_READ",
          "PATIENT_LIST",
          "PATIENT_DROPDOWN_LIST",
          "PATIENT_UPDATE",
          "PATIENT_DELETE",
          "CLAIM_CREATE",
          "CLAIM_READ",
          "CLAIM_LIST",
          "CLAIM_UPDATE",
          "CLAIM_ASSIGN",
          "CLAIM_DELETE_DRAFT",
          "FILE_SINGLE_UPLOAD",
          "FILE_BULK_UPLOAD",
          "COMMENT_CREATE",
          "COMMENT_LIST",
          "COMMENT_MARK_READ",
          "COMMENT_MANAGER_LIST",
          "COMMENT_MANAGER_CHAT_UNREAD_COUNT",
          "DASHBOARD_READ",
          "ENHANCEMENT_CREATE",
          "ENHANCEMENT_UPDATE",
          "QUERY_CREATE",
          "QUERY_UPDATE",
          "NOTIFICATION_READ_LIST",
          "NOTIFICATION_MARK_READ",
          "LEAD_LIST",
          "LEAD_UPDATE");

  private static final Set<String> HOSPITAL =
      Set.of(
          "COMMENT_MARK_CLAIM_READ",
          "USER_READ",
          "PATIENT_CREATE",
          "PATIENT_READ",
          "PATIENT_LIST",
          "PATIENT_DROPDOWN_LIST",
          "PATIENT_UPDATE",
          "PATIENT_DELETE",
          "CLAIM_CREATE",
          "CLAIM_READ",
          "CLAIM_LIST",
          "CLAIM_UPDATE",
          "CLAIM_DELETE_DRAFT",
          "FILE_SINGLE_UPLOAD",
          "FILE_BULK_UPLOAD",
          "COMMENT_CREATE",
          "COMMENT_LIST",
          "DASHBOARD_READ",
          "ENHANCEMENT_CREATE",
          "ENHANCEMENT_UPDATE",
          "QUERY_CREATE",
          "QUERY_UPDATE",
          "NOTIFICATION_READ_LIST",
          "NOTIFICATION_MARK_READ",
          "USER_UPDATE");

  private static final Set<String> HOSPITAL_MANAGER =
      Set.of(
          "COMMENT_MARK_CLAIM_READ",
          "USER_READ",
          "PATIENT_CREATE",
          "PATIENT_READ",
          "PATIENT_LIST",
          "PATIENT_DROPDOWN_LIST",
          "PATIENT_UPDATE",
          "PATIENT_DELETE",
          "CLAIM_CREATE",
          "CLAIM_READ",
          "CLAIM_LIST",
          "CLAIM_UPDATE",
          "CLAIM_DELETE_DRAFT",
          "FILE_SINGLE_UPLOAD",
          "FILE_BULK_UPLOAD",
          "COMMENT_CREATE",
          "COMMENT_LIST",
          "COMMENT_MANAGER_CHAT_UNREAD_COUNT",
          "DASHBOARD_READ",
          "ENHANCEMENT_CREATE",
          "ENHANCEMENT_UPDATE",
          "QUERY_CREATE",
          "QUERY_UPDATE",
          "NOTIFICATION_READ_LIST",
          "NOTIFICATION_MARK_READ",
          "USER_UPDATE");

  public static Set<String> of(Role role) {
    return switch (role) {
      case SUPER_ADMIN -> SUPER_ADMIN;
      case ADMIN -> ADMIN;
      case HOSPITAL -> HOSPITAL;
      case HOSPITAL_MANAGER -> HOSPITAL_MANAGER;
    };
  }
}
