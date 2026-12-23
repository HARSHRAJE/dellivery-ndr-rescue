package com.dellivery.ndrrescue.action.dto;

import com.dellivery.ndrrescue.action.enums.ActionReconciliationOutcome;
import jakarta.validation.constraints.NotNull;

public record ActionReconciliationRequest(
        @NotNull ActionReconciliationOutcome outcome
) {
}
