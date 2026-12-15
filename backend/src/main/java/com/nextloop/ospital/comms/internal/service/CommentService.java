package com.nextloop.ospital.comms.internal.service;

import com.nextloop.ospital.claims.ClaimApi;
import com.nextloop.ospital.comms.internal.persistence.Comment;
import com.nextloop.ospital.comms.internal.persistence.CommentRepository;
import com.nextloop.ospital.comms.internal.persistence.CommentType;
import com.nextloop.ospital.hospitals.HospitalApi;
import com.nextloop.ospital.hospitals.HospitalApi.HospitalView;
import com.nextloop.ospital.identity.UserDirectory;
import com.nextloop.ospital.identity.UserDirectory.UserName;
import com.nextloop.ospital.platform.error.ApiException;
import com.nextloop.ospital.platform.error.RecordNotFoundException;
import com.nextloop.ospital.platform.security.AuthenticatedUser;
import com.nextloop.ospital.platform.security.Role;
import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Comments: claim chats and manager chats (PoC routes 26 to 31). */
@Service
public class CommentService {
  /** What a client may send when writing a comment. */
  public record NewComment(
      String text, CommentType type, String claimId, String hospitalId, String fileUrl) {}

  /** Filters of the list; {@code hospitalId} (admins) asks for manager chats. */
  public record CommentFilter(
      CommentType type,
      String claimId,
      String createdBy,
      String hospitalId,
      String cursor,
      Integer take) {}

  /** A comment and who wrote it (null when that user no longer exists). */
  public record CommentRow(Comment comment, UserName creator) {}

  private final CommentRepository comments;
  private final ClaimApi claims;
  private final HospitalApi hospitals;
  private final UserDirectory users;
  private final JdbcClient jdbc;

  CommentService(
      CommentRepository comments,
      ClaimApi claims,
      HospitalApi hospitals,
      UserDirectory users,
      JdbcClient jdbc) {
    this.comments = comments;
    this.claims = claims;
    this.hospitals = hospitals;
    this.users = users;
    this.jdbc = jdbc;
  }

  // ---------------------------------------------------------------- write

  @Transactional
  public Comment create(AuthenticatedUser caller, NewComment in) {
    Role role = caller.role();
    UUID hospitalId;
    if (role.isAdmin()) {
      if (in.hospitalId() == null) {
        throw ApiException.badRequest("Hospital Id is required");
      }
      hospitalId = parse(in.hospitalId()).orElse(null);
    } else if (role == Role.HOSPITAL) {
      hospitalId = caller.id();
    } else {
      hospitalId = caller.hospitalId();
      if (hospitalId == null) {
        throw ApiException.badRequest("Assign Hospital first for role " + role);
      }
    }
    if (role == Role.HOSPITAL
        && (in.type() == CommentType.HOSPITAL_NOTE || in.hospitalId() != null)) {
      throw ApiException.badRequest("Role " + role + " can't post manager comments");
    }
    if (in.type() == CommentType.HOSPITAL_NOTE && in.claimId() != null) {
      throw ApiException.badRequest(
          in.type() + " with insuranceRequestId both can't be used at same time.");
    }
    UUID claimId = in.claimId() == null ? null : parse(in.claimId()).orElse(null);
    boolean claimBased =
        in.type() == CommentType.NOTE
            || in.type() == CommentType.QUERY
            || in.type() == CommentType.TPA_REPLY;
    if (claimBased && (claimId == null || !claims.exists(claimId))) {
      throw ApiException.badRequest("Invalid claim ID");
    }
    if (in.claimId() != null && claimId == null) {
      throw new RecordNotFoundException();
    }
    if (hospitalId == null || hospitals.find(hospitalId).isEmpty()) {
      throw new RecordNotFoundException();
    }
    return comments.saveAndFlush(
        new Comment(in.text(), in.type(), claimId, hospitalId, in.fileUrl(), false, caller.id()));
  }

  /** Marks every unread comment of a hospital (not written by the caller) as read. */
  @Transactional
  public int markHospitalRead(AuthenticatedUser caller, String hospitalId) {
    UUID id = parse(hospitalId).filter(h -> hospitals.find(h).isPresent()).orElse(null);
    if (id == null) {
      throw ApiException.badRequest("Invalid HospitalID!");
    }
    return comments.markHospitalCommentsRead(id, caller.id());
  }

  /**
   * Admins mark the comments hospitals wrote on the claim as read; hospital users mark the ones
   * admins wrote. Returns how many were marked.
   */
  @Transactional
  public int markClaimRead(AuthenticatedUser caller, String claimId) {
    if (claimId == null || claimId.isEmpty()) {
      throw ApiException.badRequest("insuranceRequestId is required");
    }
    UUID id = parse(claimId).orElse(null);
    if (id == null) {
      return 0;
    }
    List<Comment> unread = comments.unreadOfClaimNotBy(id, caller.id());
    Map<UUID, UserName> creators =
        users.findAll(
            unread.stream()
                .map(Comment::getCreatedBy)
                .collect(java.util.stream.Collectors.toSet()));
    boolean admin = caller.role().isAdmin();
    List<UUID> ids =
        unread.stream()
            .filter(
                c -> {
                  UserName creator = creators.get(c.getCreatedBy());
                  if (creator == null) {
                    return false;
                  }
                  return admin ? creator.role() == Role.HOSPITAL : creator.role().isAdmin();
                })
            .map(Comment::getId)
            .toList();
    return ids.isEmpty() ? 0 : comments.markRead(ids);
  }

  // ----------------------------------------------------------------- read

  /**
   * Newest first, with the writer of each comment. {@code take} is 10 by default, 0 gives nothing
   * and a negative number gives the rows on the other side of the cursor. A hospital manager
   * reading its hospital's comments marks them read afterwards (a side effect of the PoC kept for
   * the chat).
   */
  @Transactional
  public List<CommentRow> list(AuthenticatedUser caller, CommentFilter f) {
    Role role = caller.role();
    boolean managerChatRequested = f.hospitalId() != null && !f.hospitalId().isEmpty();
    if (role == Role.HOSPITAL) {
      if (f.claimId() == null || f.claimId().isEmpty()) {
        throw ApiException.badRequest(
            "insuranceRequestId/claim uuid is required in query param for Role " + role);
      }
      if (f.hospitalId() != null && !f.hospitalId().isEmpty()) {
        throw ApiException.badRequest("Role " + role + " can only access claim comments");
      }
    }
    UUID hospital = null;
    boolean hospitalFilter = false;
    if (role == Role.HOSPITAL) {
      hospital = caller.id();
      hospitalFilter = true;
    } else if (role == Role.HOSPITAL_MANAGER) {
      if (caller.hospitalId() == null) {
        throw ApiException.badRequest("Assign Hospital first for role " + role);
      }
      hospital = caller.hospitalId();
      hospitalFilter = true;
    } else if (managerChatRequested) {
      hospital = parse(f.hospitalId()).orElse(null);
      hospitalFilter = true;
    }

    int take = f.take() == null ? 10 : f.take();
    List<Comment> rows =
        take == 0 ? List.of() : fetch(f, hospital, hospitalFilter, managerChatRequested, take);

    Map<UUID, UserName> creators =
        users.findAll(
            new HashSet<>(
                rows.stream()
                    .map(Comment::getCreatedBy)
                    .filter(java.util.Objects::nonNull)
                    .toList()));
    List<CommentRow> result =
        rows.stream()
            .map(
                c ->
                    new CommentRow(
                        c, c.getCreatedBy() == null ? null : creators.get(c.getCreatedBy())))
            .toList();

    if (role == Role.HOSPITAL_MANAGER && caller.hospitalId() != null) {
      comments.markHospitalCommentsRead(caller.hospitalId(), caller.id());
    }
    return result;
  }

  private List<Comment> fetch(
      CommentFilter f, UUID hospital, boolean hospitalFilter, boolean forceNote, int take) {
    Specification<Comment> spec = Specification.unrestricted();
    UUID claim =
        f.claimId() == null || f.claimId().isEmpty()
            ? null
            : parse(f.claimId()).orElse(new UUID(0, 0));
    if (claim != null) {
      spec = spec.and((r, q, cb) -> cb.equal(r.get("claimId"), claim));
    }
    if (f.createdBy() != null && !f.createdBy().isEmpty()) {
      UUID by = parse(f.createdBy()).orElse(new UUID(0, 0));
      spec = spec.and((r, q, cb) -> cb.equal(r.get("createdBy"), by));
    }
    if (hospitalFilter) {
      UUID wanted = hospital == null ? new UUID(0, 0) : hospital;
      spec = spec.and((r, q, cb) -> cb.equal(r.get("hospitalId"), wanted));
    }
    CommentType type = f.type() != null ? f.type() : forceNote ? CommentType.HOSPITAL_NOTE : null;
    if (type != null) {
      CommentType wanted = type;
      spec = spec.and((r, q, cb) -> cb.equal(r.get("type"), wanted));
    }
    boolean backwards = take < 0;
    int size = Math.abs(take);
    Optional<Comment> cursor =
        f.cursor() == null || f.cursor().isEmpty()
            ? Optional.empty()
            : parse(f.cursor()).flatMap(comments::findById);
    if (cursor.isPresent()) {
      Instant at = cursor.get().getCreatedAt();
      UUID id = cursor.get().getId();
      spec =
          spec.and(
              (r, q, cb) -> {
                List<Predicate> side = new ArrayList<>();
                if (backwards) {
                  side.add(cb.greaterThan(r.get("createdAt"), at));
                  side.add(
                      cb.and(cb.equal(r.get("createdAt"), at), cb.greaterThan(r.get("id"), id)));
                } else {
                  side.add(cb.lessThan(r.get("createdAt"), at));
                  side.add(cb.and(cb.equal(r.get("createdAt"), at), cb.lessThan(r.get("id"), id)));
                }
                return cb.or(side.toArray(new Predicate[0]));
              });
    }
    Sort sort =
        backwards
            ? Sort.by(Sort.Direction.ASC, "createdAt").and(Sort.by(Sort.Direction.ASC, "id"))
            : Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"));
    List<Comment> page =
        new ArrayList<>(comments.findAll(spec, PageRequest.of(0, size, sort)).getContent());
    if (backwards) {
      Collections.reverse(page);
    }
    return page;
  }

  /** Unread manager-chat messages: the manager's own hospital, or all hospitals for admins. */
  @Transactional(readOnly = true)
  public long managerChatUnread(AuthenticatedUser caller) {
    if (caller.role() == Role.HOSPITAL_MANAGER) {
      if (caller.hospitalId() == null) {
        throw ApiException.badRequest("Assign Hospital first for role " + caller.role());
      }
      return comments.countByTypeAndHospitalIdAndReadFalseAndCreatedByNot(
          CommentType.HOSPITAL_NOTE, caller.hospitalId(), caller.id());
    }
    return comments.countByTypeAndReadFalseAndCreatedByNot(CommentType.HOSPITAL_NOTE, caller.id());
  }

  /** The latest manager-chat message of every hospital with its unread count, newest first. */
  @Transactional(readOnly = true)
  public List<Map<String, Object>> managerChats() {
    record Latest(
        UUID id,
        String text,
        String type,
        UUID hospitalId,
        Instant createdAt,
        UUID creator,
        long unread) {}
    List<Latest> latest =
        jdbc.sql(
                "select distinct on (c.hospital_id) c.id, c.text, c.type, c.hospital_id, c.created_at, c.created_by,"
                    + " (select count(*) from comms.comment c2 where c2.hospital_id is not distinct from c.hospital_id"
                    + "   and c2.type = 'HOSPITAL_NOTE' and c2.is_read = false) as unread"
                    + " from comms.comment c where c.type = 'HOSPITAL_NOTE'"
                    + " order by c.hospital_id, c.created_at desc, c.id desc")
            .query(
                (rs, i) ->
                    new Latest(
                        rs.getObject("id", UUID.class),
                        rs.getString("text"),
                        rs.getString("type"),
                        rs.getObject("hospital_id", UUID.class),
                        rs.getTimestamp("created_at").toInstant(),
                        rs.getObject("created_by", UUID.class),
                        rs.getLong("unread")))
            .list();
    Set<UUID> hospitalIds = new HashSet<>();
    Set<UUID> creatorIds = new HashSet<>();
    latest.forEach(
        l -> {
          if (l.hospitalId() != null) hospitalIds.add(l.hospitalId());
          if (l.creator() != null) creatorIds.add(l.creator());
        });
    Map<UUID, HospitalView> hospitalNames = hospitals.findAll(hospitalIds);
    Map<UUID, UserName> creators = users.findAll(creatorIds);
    return latest.stream()
        .sorted((a, b) -> b.createdAt().compareTo(a.createdAt()))
        .map(
            l -> {
              Map<String, Object> m = new LinkedHashMap<>();
              m.put("id", l.id());
              m.put("text", l.text());
              m.put("type", l.type());
              m.put("hospitalId", l.hospitalId());
              m.put("createdAt", l.createdAt());
              HospitalView h = l.hospitalId() == null ? null : hospitalNames.get(l.hospitalId());
              m.put("hospitalName", h == null ? null : h.name());
              UserName creator = l.creator() == null ? null : creators.get(l.creator());
              m.put("creatorName", creator == null ? null : creator.name());
              m.put("profileUrl", creator == null ? null : creator.profileUrl());
              m.put("unreadCount", l.unread());
              return m;
            })
        .toList();
  }

  private static Optional<UUID> parse(String text) {
    try {
      return Optional.of(UUID.fromString(text));
    } catch (RuntimeException e) {
      return Optional.empty();
    }
  }
}
