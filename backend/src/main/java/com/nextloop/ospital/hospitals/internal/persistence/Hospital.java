package com.nextloop.ospital.hospitals.internal.persistence;

import com.nextloop.ospital.platform.persistence.AuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(schema = "hospitals", name = "hospital")
public class Hospital extends AuditedEntity {
  @Column(nullable = false)
  private String name;

  @Column(name = "hospital_name")
  private String hospitalName;

  @JdbcTypeCode(SqlTypes.ARRAY)
  @Column(name = "rate_list_file_names", nullable = false)
  private List<String> rateListFileNames = new ArrayList<>();

  @Column(name = "rate_list_url")
  private String rateListUrl;

  protected Hospital() {}

  public Hospital(UUID id, String name, String hospitalName, List<String> rateListFileNames) {
    super(id);
    this.name = name;
    this.hospitalName = hospitalName;
    this.rateListFileNames =
        rateListFileNames == null ? new ArrayList<>() : new ArrayList<>(rateListFileNames);
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public String getHospitalName() {
    return hospitalName;
  }

  public void setHospitalName(String hospitalName) {
    this.hospitalName = hospitalName;
  }

  public List<String> getRateListFileNames() {
    return rateListFileNames;
  }

  public void setRateListFileNames(List<String> names) {
    this.rateListFileNames = new ArrayList<>(names);
  }

  public String getRateListUrl() {
    return rateListUrl;
  }
}
