package com.lab.pricing.quarkus;

import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

@Provider
public class PricingEngineExceptionMapper implements ExceptionMapper<IllegalArgumentException> {
    @Override
    public Response toResponse(IllegalArgumentException exception) {
        ProblemDetail problem =
                new ProblemDetail("about:blank", "Bad Request",
                        Response.Status.BAD_REQUEST.getStatusCode(), exception.getMessage());
        return Response.status(Response.Status.BAD_REQUEST)
                .type(MediaType.valueOf("application/problem+json")).entity(problem).build();
    }

    public record ProblemDetail(String type, String title, int status, String detail) {
    }
}
