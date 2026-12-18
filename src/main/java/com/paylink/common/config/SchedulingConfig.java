package com.paylink.common.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Enables Spring scheduling independently of module-specific scheduler toggles. */
@Configuration
@EnableScheduling
public class SchedulingConfig {}
