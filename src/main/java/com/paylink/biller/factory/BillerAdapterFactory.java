package com.paylink.biller.factory;

import com.paylink.biller.contract.BillerAdapter;
import com.paylink.biller.contract.BillerRouting;
import com.paylink.biller.exception.BillerIntegrationException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Selects exactly one provider adapter by catalog provider code (Adapter + Factory patterns). */
@Component
public class BillerAdapterFactory {

  private final Map<String, BillerAdapter> adapters = new HashMap<>();

  public BillerAdapterFactory(List<BillerAdapter> adapterBeans) {
    for (BillerAdapter adapter : adapterBeans) {
      String key = adapter.providerCode().toUpperCase();
      if (adapters.putIfAbsent(key, adapter) != null) {
        throw new IllegalStateException("Duplicate BillerAdapter bean for provider " + key);
      }
    }
  }

  public BillerAdapter adapterFor(BillerRouting routing) {
    BillerAdapter adapter = adapters.get(routing.providerCode().toUpperCase());
    if (adapter == null || !adapter.supports(routing)) {
      throw BillerIntegrationException.noAdapter(routing.providerCode());
    }
    return adapter;
  }

  public Set<String> supportedProviders() {
    return Set.copyOf(adapters.keySet());
  }
}
