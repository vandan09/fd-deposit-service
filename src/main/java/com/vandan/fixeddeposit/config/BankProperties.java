package com.vandan.fixeddeposit.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "bank")
public record BankProperties(String baseUrl, Duration readTimeout) {
}
