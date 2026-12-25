package com.lab.pricing.persistence;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class PricingEngineClientConfiguration {

    @Bean
    public RestClient pricingEngineRestClient(
            RestClient.Builder builder,
            @Value("${pricing.engine.base-url:http://pricing-engine:8081}") String baseUrl) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(2));
        requestFactory.setReadTimeout(Duration.ofSeconds(3));
        return builder.baseUrl(baseUrl).requestFactory(requestFactory).build();
    }
}
