package com.paylink.payment.fee;

import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * Maps biller/service codes to a fee category.
 *
 * <p>Service codes are checked before biller codes so a provider can offer multiple categories.
 * Unknown billers fall back to the standard utility fee.
 */
@Component
public class BillerCategoryResolver {

  public BillerCategory resolve(String billerCode, String serviceCode) {
    String key = normalize(serviceCode) + " " + normalize(billerCode);

    if (key.contains("INTERNET")) {
      return BillerCategory.INTERNET;
    }
    if (key.contains("MOBILE")
        || key.contains("TOPUP")
        || key.contains("TOP-UP")
        || key.contains("TOP_UP")) {
      return BillerCategory.MOBILE_TOPUP;
    }
    return BillerCategory.UTILITY;
  }

  private static String normalize(String value) {
    return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
  }
}
