package com.nextloop.ospital.hospitals.internal.service;

import com.nextloop.ospital.hospitals.HospitalApi;
import com.nextloop.ospital.hospitals.internal.persistence.Hospital;
import com.nextloop.ospital.hospitals.internal.persistence.HospitalRepository;
import com.nextloop.ospital.platform.error.RecordNotFoundException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class HospitalService implements HospitalApi {
  private final HospitalRepository repository;

  HospitalService(HospitalRepository repository) {
    this.repository = repository;
  }

  @Override
  @Transactional
  public void create(UUID id, String name, List<String> rateListFileNames) {
    repository.saveAndFlush(new Hospital(id, name, rateListFileNames));
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<HospitalView> find(UUID id) {
    return repository.findById(id).map(HospitalService::view);
  }

  @Override
  @Transactional(readOnly = true)
  public Map<UUID, HospitalView> findAll(Collection<UUID> ids) {
    if (ids.isEmpty()) {
      return Map.of();
    }
    return repository.findAllById(ids).stream()
        .map(HospitalService::view)
        .collect(Collectors.toMap(HospitalView::id, Function.identity()));
  }

  @Override
  @Transactional
  public void update(UUID id, String name, List<String> rateListFileNames) {
    Hospital hospital = repository.findById(id).orElseThrow(RecordNotFoundException::new);
    if (name != null) {
      hospital.setName(name);
    }
    if (rateListFileNames != null) {
      hospital.setRateListFileNames(rateListFileNames);
    }
    repository.saveAndFlush(hospital);
  }

  private static HospitalView view(Hospital h) {
    return new HospitalView(h.getId(), h.getName(), List.copyOf(h.getRateListFileNames()));
  }
}
