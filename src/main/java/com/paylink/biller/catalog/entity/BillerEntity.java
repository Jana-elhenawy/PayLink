package com.paylink.biller.catalog.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Catalog entry for one biller provider. Owned by the Biller Catalog module. */
@Entity
@Table(name = "biller")
public class BillerEntity {

  @Id
  @Column(name = "biller_id", nullable = false)
  private UUID billerId;

  @Column(
      name = "biller_code",
      nullable = false,
      length = 50,
      unique = true,
      columnDefinition = "varchar(50)")
  private String billerCode;

  @Column(name = "biller_name", nullable = false, length = 100, columnDefinition = "nvarchar(100)")
  private String billerName;

  @Column(name = "biller_type", nullable = false, length = 50, columnDefinition = "varchar(50)")
  private String billerType;

  @Column(name = "provider_code", nullable = false, length = 50, columnDefinition = "varchar(50)")
  private String providerCode;

  @Column(name = "active", nullable = false)
  private boolean active;

  @Column(name = "created_at", nullable = false, columnDefinition = "datetime2(0)")
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false, columnDefinition = "datetime2(0)")
  private Instant updatedAt;

  @OneToMany(
      mappedBy = "biller",
      fetch = FetchType.LAZY,
      cascade = CascadeType.ALL,
      orphanRemoval = true)
  private List<BillerServiceEntity> services = new ArrayList<>();

  public UUID getBillerId() {
    return billerId;
  }

  public void setBillerId(UUID billerId) {
    this.billerId = billerId;
  }

  public String getBillerCode() {
    return billerCode;
  }

  public void setBillerCode(String billerCode) {
    this.billerCode = billerCode;
  }

  public String getBillerName() {
    return billerName;
  }

  public void setBillerName(String billerName) {
    this.billerName = billerName;
  }

  public String getBillerType() {
    return billerType;
  }

  public void setBillerType(String billerType) {
    this.billerType = billerType;
  }

  public String getProviderCode() {
    return providerCode;
  }

  public void setProviderCode(String providerCode) {
    this.providerCode = providerCode;
  }

  public boolean isActive() {
    return active;
  }

  public void setActive(boolean active) {
    this.active = active;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(Instant createdAt) {
    this.createdAt = createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }

  public void setUpdatedAt(Instant updatedAt) {
    this.updatedAt = updatedAt;
  }

  public List<BillerServiceEntity> getServices() {
    return services;
  }

  public void setServices(List<BillerServiceEntity> services) {
    this.services = services;
  }
}
