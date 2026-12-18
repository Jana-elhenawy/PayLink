package com.paylink.notification.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.paylink.biller.callback.repository.CallbackEventRepository;
import com.paylink.biller.callback.service.TopUpNetCallbackRecoveryScheduler;
import com.paylink.common.config.SchedulingConfig;
import com.paylink.notification.service.NotificationRetryScheduler;
import com.paylink.notification.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;

class NotificationSchedulingConfigTest {

  private final ApplicationContextRunner contextRunner =
      new ApplicationContextRunner()
          .withConfiguration(
              AutoConfigurations.of(
                  org.springframework.boot.autoconfigure.context
                      .ConfigurationPropertiesAutoConfiguration.class))
          .withUserConfiguration(
              SchedulingConfig.class,
              NotificationConfig.class,
              NotificationRetryScheduler.class,
              TopUpNetCallbackRecoveryScheduler.class,
              TestDependencies.class);

  @Test
  void notificationRetriesDisabledButCallbackRecoveryRemainsEnabled() {
    contextRunner
        .withPropertyValues("paylink.notifications.scheduling-enabled=false")
        .withInitializer(context -> context.getEnvironment().setActiveProfiles("billers"))
        .run(
            context -> {
              assertThat(context).hasSingleBean(SchedulingConfig.class);
              assertThat(context).hasSingleBean(ScheduledAnnotationBeanPostProcessor.class);
              assertThat(context).hasSingleBean(TopUpNetCallbackRecoveryScheduler.class);
              assertThat(context).doesNotHaveBean(NotificationRetryScheduler.class);
            });
  }

  @Test
  void notificationRetriesEnabledByDefaultWhenPropertyAbsent() {
    contextRunner
        .withInitializer(context -> context.getEnvironment().setActiveProfiles("billers"))
        .run(
            context -> {
              assertThat(context).hasSingleBean(NotificationRetryScheduler.class);
              assertThat(context).hasSingleBean(TopUpNetCallbackRecoveryScheduler.class);
            });
  }

  @Test
  void notificationRetriesEnabledWhenPropertyTrue() {
    contextRunner
        .withPropertyValues("paylink.notifications.scheduling-enabled=true")
        .run(context -> assertThat(context).hasSingleBean(NotificationRetryScheduler.class));
  }

  @Configuration
  static class TestDependencies {
    @Bean
    NotificationService notificationService() {
      return mock(NotificationService.class);
    }

    @Bean
    CallbackEventRepository callbackEventRepository() {
      return mock(CallbackEventRepository.class);
    }

    @Bean
    ApplicationEventPublisher applicationEventPublisher() {
      return mock(ApplicationEventPublisher.class);
    }
  }
}
