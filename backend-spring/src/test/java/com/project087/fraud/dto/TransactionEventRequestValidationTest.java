package com.project087.fraud.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransactionEventRequestValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void rejectsNegativeAmountInvalidHourAndInvalidChannel() {
        TransactionEventRequest bad = new TransactionEventRequest(
                "TXN-BAD",
                "CASH",
                "   ",
                "MRC01",
                new BigDecimal("0.00"),
                "FOOD",
                25,
                0, 0, 0, BigDecimal.ZERO,
                0, 0, 0, 0, 0, 0,
                null, null, 0
        );
        var violations = validator.validate(bad);
        assertFalse(violations.isEmpty());
        assertTrue(violations.size() >= 4);
    }
}
