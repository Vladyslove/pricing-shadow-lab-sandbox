package com.lab.pricing.events;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "pricing.outbox", name = "enabled", havingValue = "true")
@EnableScheduling
public class PriceUpdateOutboxConfiguration {
}
