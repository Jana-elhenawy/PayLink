package com.paylink.biller.factory;

import com.paylink.biller.contract.BillerAdapter;
import com.paylink.biller.contract.BillerRouting;
import com.paylink.biller.exception.BillerIntegrationException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Selects the matching provider adapter by catalog provider code and routing compatibility (Adapter
 * + Factory patterns).
 */
@Component
@Profile("billers")
public class BillerAdapterFactory {

  private final Map<String, List<BillerAdapter>> adaptersByProvider = new HashMap<>();

  public BillerAdapterFactory(List<BillerAdapter> adapterBeans) {
    Map<String, Set<String>> registeredVersionsByProvider = new HashMap<>();
    for (BillerAdapter adapter : adapterBeans) {
      String providerKey = normalize(adapter.providerCode());
      if (providerKey.isEmpty()) {
        throw new IllegalStateException("BillerAdapter providerCode must not be blank");
      }
      String versionKey = normalize(adapter.apiVersion());
      Set<String> versions =
          registeredVersionsByProvider.computeIfAbsent(providerKey, ignored -> new HashSet<>());
      if (!versions.add(versionKey)) {
        throw new IllegalStateException(
            "Duplicate BillerAdapter bean for provider "
                + providerKey
                + (versionKey.isEmpty() ? "" : " and apiVersion " + versionKey));
      }
      adaptersByProvider.computeIfAbsent(providerKey, ignored -> new ArrayList<>()).add(adapter);
    }
  }

  public BillerAdapter adapterFor(BillerRouting routing) {
    String providerKey = normalize(routing.providerCode());
    List<BillerAdapter> candidates = adaptersByProvider.getOrDefault(providerKey, List.of());
    List<BillerAdapter> matches =
        candidates.stream().filter(adapter -> adapter.supports(routing)).toList();
    if (matches.isEmpty()) {
      throw BillerIntegrationException.noAdapter(routing.providerCode());
    }
    if (matches.size() > 1) {
      throw new IllegalStateException(
          "Ambiguous BillerAdapter registration for provider "
              + providerKey
              + " and apiVersion "
              + routing.apiVersion());
    }
    return matches.get(0);
  }

  public Set<String> supportedProviders() {
    return Set.copyOf(adaptersByProvider.keySet());
  }

  private static String normalize(String value) {
    return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
  }
}
