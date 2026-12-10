package com.nextloop.ospital.leads.internal.service;

import com.nextloop.ospital.leads.LeadReceived;
import com.nextloop.ospital.leads.internal.persistence.Lead;
import com.nextloop.ospital.leads.internal.persistence.LeadRepository;
import com.nextloop.ospital.leads.internal.persistence.LeadStatus;
import com.nextloop.ospital.platform.error.RecordNotFoundException;
import com.nextloop.ospital.platform.paging.PageQuery;
import com.nextloop.ospital.platform.paging.PagedResult;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Business logic of the leads module. Knows nothing about HTTP; web types are mapped by the
 * controller.
 */
@Service
public class LeadService {
  /** New enquiry as the service sees it. */
  public record NewLead(
      String name,
      String hospital,
      String phone,
      String email,
      String city,
      String volume,
      String message) {}

  /** Filters of the list screen. */
  public record LeadFilter(LeadStatus status, String search) {}

  private final LeadRepository repository;
  private final ApplicationEventPublisher events;

  LeadService(LeadRepository repository, ApplicationEventPublisher events) {
    this.repository = repository;
    this.events = events;
  }

  @Transactional
  public UUID create(NewLead in) {
    Lead lead =
        repository.save(
            new Lead(
                in.name(),
                in.hospital(),
                in.phone(),
                in.email(),
                in.city(),
                in.volume(),
                in.message()));
    events.publishEvent(
        new LeadReceived(lead.getId(), lead.getName(), lead.getHospital(), lead.getPhone()));
    return lead.getId();
  }

  @Transactional(readOnly = true)
  public PagedResult<Lead> list(LeadFilter filter, PageQuery page) {
    Specification<Lead> spec = Specification.unrestricted();
    if (filter.status() != null) {
      spec = spec.and((root, q, cb) -> cb.equal(root.get("status"), filter.status()));
    }
    if (filter.search() != null && !filter.search().isEmpty()) {
      String like = "%" + escapeLike(filter.search().toLowerCase(java.util.Locale.ROOT)) + "%";
      spec =
          spec.and(
              (root, q, cb) ->
                  cb.or(
                      cb.like(cb.lower(root.get("name")), like, '\\'),
                      cb.like(cb.lower(root.get("hospital")), like, '\\'),
                      cb.like(cb.lower(root.get("phone")), like, '\\'),
                      cb.like(cb.lower(root.get("email")), like, '\\')));
    }
    Specification<Lead> finalSpec = spec;
    return page.run(
        () -> repository.count(finalSpec),
        pageable -> List.copyOf(repository.findAll(finalSpec, pageable).getContent()));
  }

  @Transactional
  public Lead updateStatus(UUID id, LeadStatus status) {
    Lead lead = repository.findById(id).orElseThrow(RecordNotFoundException::new);
    lead.setStatus(status);
    return repository.saveAndFlush(lead);
  }

  /** Makes user text literal inside a LIKE pattern; backslash is the escape character. */
  static String escapeLike(String text) {
    return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
  }
}
