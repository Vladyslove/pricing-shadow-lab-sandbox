package com.lab.pricing.core.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class BigDecimalPitfallsTest {

    @Test
    void binaryFloatingPointDoesNotRepresentAllDecimalFractionsExactly() {
        assertNotEquals(0.3, 0.1 + 0.2);
    }

    @Test
    void constructingBigDecimalFromDoublePreservesItsBinaryApproximation() {
        BigDecimal fromDouble = new BigDecimal(0.1);
        BigDecimal fromText = new BigDecimal("0.1");

        assertNotEquals(0, fromDouble.compareTo(fromText));
        assertEquals(0, fromText.compareTo(new BigDecimal("0.10")));
    }

    @Test
    void equalsUsesScaleButCompareToUsesNumericValue() {
        BigDecimal oneDecimalPlace = new BigDecimal("10.0");
        BigDecimal twoDecimalPlaces = new BigDecimal("10.00");

        assertFalse(oneDecimalPlace.equals(twoDecimalPlaces));
        assertEquals(0, oneDecimalPlace.compareTo(twoDecimalPlaces));
    }

    @Test
    void nonTerminatingDivisionRequiresAnExplicitRoundingRule() {
        assertThrows(
                ArithmeticException.class,
                () -> BigDecimal.ONE.divide(new BigDecimal("3")).toPlainString());
    }
}
