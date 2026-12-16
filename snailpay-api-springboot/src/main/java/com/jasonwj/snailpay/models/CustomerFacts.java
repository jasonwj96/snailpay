package com.jasonwj.snailpay.models;

import java.time.LocalDate;

/** The few customer columns eligibility looks at. Read with SQL so it doesn't depend on the entity class. */
public record CustomerFacts(
        String status,
        String kycStatus,
        boolean emailVerified,
        boolean phoneVerified,
        LocalDate dateOfBirth,
        String state
) {
}
