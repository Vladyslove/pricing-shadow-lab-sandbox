package com.lab.pricing.persistence;

public final class InvalidPriceCalculationIdException extends RuntimeException {

    public InvalidPriceCalculationIdException() {
        super("Invalid price calculation ID.");
    }
}
