package com.lab.pricing.persistence;

import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetchingEnvironment;
import org.springframework.graphql.data.method.annotation.GraphQlExceptionHandler;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.web.bind.annotation.ControllerAdvice;

@ControllerAdvice
public class PricingGraphQlExceptionHandler {

    @GraphQlExceptionHandler
    public GraphQLError handleInvalidPriceCalculationId(
            InvalidPriceCalculationIdException exception,
            DataFetchingEnvironment environment) {
        return GraphqlErrorBuilder.newError(environment).errorType(ErrorType.BAD_REQUEST)
                .message(exception.getMessage()).build();
    }
}
