package com.vandan.fixeddeposit.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "deposits")
public record DepositProperties(long minAmount) {
}
