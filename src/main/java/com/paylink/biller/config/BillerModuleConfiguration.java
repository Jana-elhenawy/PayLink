package com.paylink.biller.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(BillerIntegrationProperties.class)
public class BillerModuleConfiguration {}
