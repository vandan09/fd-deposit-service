package com.vandan.fixeddeposit.api;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.vandan.fixeddeposit.config.DepositProperties;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;

/**
 * Collects every problem in one go (headers and body) so the caller can fix them all at once.
 * One error per field.
 */
@Component
public class DepositRequestValidator {

    private static final List<String> FIELD_ORDER = List.of(
            "Idempotency-Key", "X-Client-Id", "body", "customerRef", "sourceAccount", "amount", "tenureMonths");

    private final Validator validator;
    private final BigDecimal minAmount;

    public DepositRequestValidator(Validator validator, DepositProperties properties) {
        this.validator = validator;
        this.minAmount = BigDecimal.valueOf(properties.minAmount());
    }

    public List<ErrorResponse.FieldError> validate(String idempotencyKey, String clientId, DepositRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();

        if (!StringUtils.hasText(idempotencyKey)) {
            errors.put("Idempotency-Key", "header is required");
        }
        if (!StringUtils.hasText(clientId)) {
            errors.put("X-Client-Id", "header is required");
        }

        if (request == null) {
            errors.put("body", "is required");
        } else {
            for (ConstraintViolation<DepositRequest> violation : validator.validate(request)) {
                errors.putIfAbsent(violation.getPropertyPath().toString(), violation.getMessage());
            }
            checkAmount(request.amount(), errors);
        }

        List<ErrorResponse.FieldError> result = new ArrayList<>();
        for (String field : FIELD_ORDER) {
            if (errors.containsKey(field)) {
                result.add(new ErrorResponse.FieldError(field, errors.get(field)));
            }
        }
        return result;
    }

    private void checkAmount(BigDecimal amount, Map<String, String> errors) {
        if (amount == null) {
            errors.put("amount", "is required");
        } else if (amount.stripTrailingZeros().scale() > 0) {
            errors.put("amount", "must be a whole number");
        } else if (amount.compareTo(minAmount) < 0) {
            errors.put("amount", "must be at least " + minAmount);
        }
    }
}
