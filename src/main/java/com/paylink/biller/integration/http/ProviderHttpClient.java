package com.paylink.biller.integration.http;

import com.paylink.biller.contract.BillerRouting;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Profile;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Builds and reuses HTTP clients whose connect and read timeouts both honour BR-11. */
@Component
@Profile("billers")
public class ProviderHttpClient {

  private final Map<ClientKey, RestClient> clients = new ConcurrentHashMap<>();

  public RestClient client(BillerRouting routing) {
    ClientKey key = new ClientKey(routing.baseUrl(), routing.timeout());
    return clients.computeIfAbsent(key, ProviderHttpClient::buildClient);
  }

  private static RestClient buildClient(ClientKey key) {
    SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
    factory.setConnectTimeout(key.timeout());
    factory.setReadTimeout(key.timeout());
    return RestClient.builder().baseUrl(key.baseUrl()).requestFactory(factory).build();
  }

  private record ClientKey(String baseUrl, Duration timeout) {}
}
