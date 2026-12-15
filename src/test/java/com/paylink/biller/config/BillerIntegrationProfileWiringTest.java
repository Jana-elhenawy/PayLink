package com.paylink.biller.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.biller.callback.controller.BillerCallbackController;
import com.paylink.biller.callback.repository.CallbackEventRepository;
import com.paylink.biller.callback.service.CallbackEventWriter;
import com.paylink.biller.callback.service.CallbackStateLookup;
import com.paylink.biller.callback.service.TopUpNetCallbackService;
import com.paylink.biller.catalog.service.BillerCatalogService;
import com.paylink.biller.contract.InquiryAmountCache;
import com.paylink.biller.factory.BillerAdapterFactory;
import com.paylink.biller.integration.BillerIntegrationService;
import com.paylink.biller.integration.aquaco.AquaCoAdapter;
import com.paylink.biller.integration.electroco.ElectroCoAdapter;
import com.paylink.biller.integration.http.ProviderHttpClient;
import com.paylink.biller.integration.topupnet.TopUpNetAdapter;
import com.paylink.payment.port.BillerPort;
import com.paylink.payment.port.PaymentPortConfiguration;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.boot.context.annotation.UserConfigurations;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

class BillerIntegrationProfileWiringTest {

  @Configuration
  static class TestSupportConfiguration {
    @Bean
    BillerCatalogService billerCatalogService() {
      return Mockito.mock(BillerCatalogService.class);
    }

    @Bean
    InquiryAmountCache inquiryAmountCache() {
      return new InquiryAmountCache();
    }

    @Bean
    CallbackEventRepository callbackEventRepository() {
      return Mockito.mock(CallbackEventRepository.class);
    }

    @Bean
    CallbackStateLookup callbackStateLookup() {
      return reference -> java.util.Optional.empty();
    }
  }

  private ApplicationContextRunner baseRunner() {
    return new ApplicationContextRunner()
        .withConfiguration(
            UserConfigurations.of(
                PaymentPortConfiguration.class,
                BillerModuleConfiguration.class,
                TestSupportConfiguration.class))
        .withUserConfiguration(
            BillerAdapterFactory.class,
            ProviderHttpClient.class,
            ElectroCoAdapter.class,
            AquaCoAdapter.class,
            TopUpNetAdapter.class,
            BillerIntegrationService.class,
            CallbackEventWriter.class,
            TopUpNetCallbackService.class,
            BillerCallbackController.class);
  }

  @Test
  void defaultProfileUsesFallbackAndDoesNotRegisterActiveIntegration() {
    baseRunner()
        .run(
            context -> {
              assertTrue(context.containsBean("fallbackBillerPort"));
              assertFalse(context.containsBean("billerIntegrationService"));
              assertFalse(context.containsBean("electroCoAdapter"));
              assertFalse(context.containsBean("billerCallbackController"));
              assertFalse(context.containsBean("topUpNetCallbackService"));

              Map<String, BillerPort> ports = context.getBeansOfType(BillerPort.class);
              assertEquals(1, ports.size());
              assertTrue(ports.containsKey("fallbackBillerPort"));
            });
  }

  @Test
  void billersProfileRegistersIntegrationAdaptersAndCallbackComponents() throws IOException {
    List<PropertySource<?>> yaml =
        new YamlPropertySourceLoader()
            .load("application-billers", new ClassPathResource("application-billers.yml"));

    ApplicationContextRunner runner =
        baseRunner().withPropertyValues("spring.profiles.active=billers");
    for (PropertySource<?> source : yaml) {
      runner =
          runner.withInitializer(ctx -> ctx.getEnvironment().getPropertySources().addLast(source));
    }

    runner.run(
        context -> {
          assertTrue(context.containsBean("billerIntegrationService"));
          assertTrue(context.containsBean("electroCoAdapter"));
          assertTrue(context.containsBean("aquaCoAdapter"));
          assertTrue(context.containsBean("topUpNetAdapter"));
          assertTrue(context.containsBean("billerCallbackController"));
          assertTrue(context.containsBean("topUpNetCallbackService"));
          assertFalse(context.containsBean("fallbackBillerPort"));

          Map<String, BillerPort> ports = context.getBeansOfType(BillerPort.class);
          assertEquals(1, ports.size());
          assertTrue(ports.containsKey("billerIntegrationService"));

          BillerIntegrationProperties properties =
              context.getBean(BillerIntegrationProperties.class);
          assertNotNull(properties.getProviders().get("ELECTROCO"));
          assertEquals("/mock/electroco/inquiry", properties.getElectroco().getInquiryPath());
          assertEquals(
              "http://localhost:8080",
              properties.getProviders().get("ELECTROCO").getBaseUrl());
        });
  }
}
