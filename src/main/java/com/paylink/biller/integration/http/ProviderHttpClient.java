package com.paylink.biller.integration.http;

import com.paylink.biller.contract.BillerRouting;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Builds an HTTP client whose connect and read timeouts both honour BR-11. */
@Component
public class ProviderHttpClient {

  @SuppressWarnings("deprecation")
  public RestClient client(BillerRouting routing) {
    SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
    int timeoutMillis = (int) routing.timeout().toMillis();
    factory.setConnectTimeout(timeoutMillis);
    factory.setReadTimeout(timeoutMillis);
    return RestClient.builder().baseUrl(routing.baseUrl()).requestFactory(factory).build();
  }
}
