package com.nextloop.ospital.claims.internal.service;

import com.nextloop.ospital.claims.internal.persistence.ClaimDocument;
import com.nextloop.ospital.claims.internal.persistence.ClaimDocumentRepository;
import com.nextloop.ospital.claims.internal.persistence.DocumentType;
import com.nextloop.ospital.claims.internal.service.ClaimData.DocumentInput;
import com.nextloop.ospital.platform.error.ApiException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import org.springframework.stereotype.Component;

/** Creates and edits the documents of an enhancement or a query (same rules as claim documents). */
@Component
class ChildDocuments {
  /** What a create or update request did to documents. */
  record Changes(List<ClaimDocument> created, List<ClaimDocument> edited) {
    List<ClaimDocument> all() {
      List<ClaimDocument> all = new ArrayList<>(created);
      all.addAll(edited);
      return all;
    }
  }

  private final ClaimDocumentRepository documents;

  ChildDocuments(ClaimDocumentRepository documents) {
    this.documents = documents;
  }

  /**
   * New documents (no id) are created; documents with an id must belong to the parent and are
   * edited.
   */
  Changes apply(
      List<DocumentInput> input,
      UUID claimId,
      UUID enhancementId,
      UUID queryId,
      UUID uploader,
      Predicate<ClaimDocument> belongsToParent) {
    List<ClaimDocument> created = new ArrayList<>();
    List<ClaimDocument> edited = new ArrayList<>();
    for (DocumentInput d : input) {
      if (d.id() == null) {
        created.add(
            new ClaimDocument(
                d.fileName(),
                DocumentType.valueOf(d.type()),
                d.remark() == null || d.remark().isEmpty() ? null : d.remark(),
                uploader,
                claimId,
                enhancementId,
                queryId));
      } else {
        ClaimDocument existing = find(d.id(), belongsToParent);
        existing.edit(d.fileName(), DocumentType.valueOf(d.type()), d.remark(), uploader);
        edited.add(existing);
      }
    }
    documents.saveAllAndFlush(created);
    documents.saveAllAndFlush(edited);
    return new Changes(created, edited);
  }

  private ClaimDocument find(String id, Predicate<ClaimDocument> belongsToParent) {
    try {
      return documents
          .findById(UUID.fromString(id))
          .filter(belongsToParent)
          .orElseThrow(() -> ApiException.badRequest("Invalid document ID: " + id));
    } catch (IllegalArgumentException e) {
      throw ApiException.badRequest("Invalid document ID: " + id);
    }
  }
}
