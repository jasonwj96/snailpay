package com.jasonwj.snailpay.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableConfigurationProperties(AuthProperties.class)
@EnableScheduling // for AbandonedRegistrationCleanup
public class AuthConfig {
}