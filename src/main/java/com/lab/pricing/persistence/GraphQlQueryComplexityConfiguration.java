package com.lab.pricing.persistence;

import graphql.analysis.MaxQueryComplexityInstrumentation;
import org.springframework.boot.graphql.autoconfigure.GraphQlSourceBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class GraphQlQueryComplexityConfiguration {

    private static final int MAX_QUERY_COMPLEXITY = 100;

    @Bean
    public GraphQlSourceBuilderCustomizer graphQlQueryComplexityLimit() {
        return builder -> builder.configureGraphQl(
                graphQl -> graphQl.instrumentation(
                        new MaxQueryComplexityInstrumentation(MAX_QUERY_COMPLEXITY)));
    }
}
