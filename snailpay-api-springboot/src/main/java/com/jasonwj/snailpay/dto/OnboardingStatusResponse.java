package com.jasonwj.snailpay.dto;

import com.jasonwj.snailpay.enums.CustomerStatus;
import com.jasonwj.snailpay.enums.KycStatus;
import com.jasonwj.snailpay.enums.OnboardingStep;

import java.time.Instant;

public record OnboardingStatusResponse(
        String externalId,
        String email,
        CustomerStatus status,
        KycStatus kycStatus,
        Instant createdAt,
        Instant updatedAt,
        boolean emailVerified,
        boolean phoneVerified,
        OnboardingStep nextStep
) {
}