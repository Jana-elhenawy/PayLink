package com.paylink.biller.exception;

import com.paylink.common.exception.PayLinkException;
import org.springframework.http.HttpStatus;

/** Catalog error carrying one of the PayLink reason codes from the SRS. */
public class BillerCatalogException extends PayLinkException {

  public BillerCatalogException(String code, String message, HttpStatus status) {
    super(code, message, status);
  }

  public static BillerCatalogException notFound(String billerCode) {
    return new BillerCatalogException(
        "BILLER_NOT_FOUND", "Unknown biller: " + billerCode, HttpStatus.NOT_FOUND);
  }

  public static BillerCatalogException unsupportedService(String billerCode, String serviceCode) {
    return new BillerCatalogException(
        "UNSUPPORTED_SERVICE",
        "Biller " + billerCode + " does not support service " + serviceCode,
        HttpStatus.BAD_REQUEST);
  }

  public static BillerCatalogException disabled(String billerCode) {
    return new BillerCatalogException(
        "BILLER_DISABLED", "Biller service is disabled: " + billerCode, HttpStatus.FORBIDDEN);
  }

  public static BillerCatalogException invalid(String message) {
    return new BillerCatalogException("INVALID_INPUT", message, HttpStatus.BAD_REQUEST);
  }
}
