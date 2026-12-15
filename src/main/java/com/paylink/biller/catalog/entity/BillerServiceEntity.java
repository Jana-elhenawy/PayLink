package com.paylink.biller.catalog.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** One service offered by a biller, with the information required by the payment flow. */
@Entity
@Table(name = "SERVICE")
public class BillerServiceEntity {

  @Id
  @Column(name = "service_id", nullable = false)
  private UUID serviceId;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "biller_id", nullable = false)
  private BillerEntity biller;

  @Column(name = "service_code", nullable = false, length = 50, columnDefinition = "varchar(50)")
  private String serviceCode;

  @Column(name = "service_name", nullable = false, length = 100, columnDefinition = "nvarchar(100)")
  private String serviceName;

  @Column(
      name = "service_category",
      nullable = false,
      length = 50,
      columnDefinition = "varchar(50)")
  private String serviceCategory;

  @Column(
      name = "required_fields",
      nullable = false,
      length = 255,
      columnDefinition = "nvarchar(255)")
  private String requiredFields;

  @Column(name = "min_amount", nullable = false, precision = 19, scale = 2)
  private BigDecimal minAmount;

  @Column(name = "max_amount", nullable = false, precision = 19, scale = 2)
  private BigDecimal maxAmount;

  @Column(name = "active", nullable = false)
  private boolean active;

  @Column(name = "inquiry_supported", nullable = false)
  private boolean inquirySupported;

  @Column(name = "created_at", nullable = false, columnDefinition = "datetime2(0)")
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false, columnDefinition = "datetime2(0)")
  private Instant updatedAt;

  public UUID getServiceId() {
    return serviceId;
  }

  public void setServiceId(UUID serviceId) {
    this.serviceId = serviceId;
  }

  public BillerEntity getBiller() {
    return biller;
  }

  public void setBiller(BillerEntity biller) {
    this.biller = biller;
  }

  public String getServiceCode() {
    return serviceCode;
  }

  public void setServiceCode(String serviceCode) {
    this.serviceCode = serviceCode;
  }

  public String getServiceName() {
    return serviceName;
  }

  public void setServiceName(String serviceName) {
    this.serviceName = serviceName;
  }

  public String getServiceCategory() {
    return serviceCategory;
  }

  public void setServiceCategory(String serviceCategory) {
    this.serviceCategory = serviceCategory;
  }

  public String getRequiredFields() {
    return requiredFields;
  }

  public void setRequiredFields(String requiredFields) {
    this.requiredFields = requiredFields;
  }

  public BigDecimal getMinAmount() {
    return minAmount;
  }

  public void setMinAmount(BigDecimal minAmount) {
    this.minAmount = minAmount;
  }

  public BigDecimal getMaxAmount() {
    return maxAmount;
  }

  public void setMaxAmount(BigDecimal maxAmount) {
    this.maxAmount = maxAmount;
  }

  public boolean isActive() {
    return active;
  }

  public void setActive(boolean active) {
    this.active = active;
  }

  public boolean isInquirySupported() {
    return inquirySupported;
  }

  public void setInquirySupported(boolean inquirySupported) {
    this.inquirySupported = inquirySupported;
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
}
