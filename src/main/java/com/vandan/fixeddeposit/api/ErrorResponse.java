package com.vandan.fixeddeposit.api;

import java.util.List;

public record ErrorResponse(
        String reasonCode,
        String message,
        RejectType rejectType,
        String transactionRef,
        List<FieldError> errors) {

    /** SOFT: trying again may work. HARD: it won't, something has to change first. */
    public enum RejectType {
        SOFT,
        HARD
    }

    public record FieldError(String field, String message) {
    }
}
