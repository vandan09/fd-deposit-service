package com.vandan.fixeddeposit.api;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.vandan.fixeddeposit.api.ErrorResponse.RejectType;
import com.vandan.fixeddeposit.bank.BankUnavailableException;
import com.vandan.fixeddeposit.service.DepositNotFoundException;
import com.vandan.fixeddeposit.service.TransactionRefGenerator;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Every error leaves the service in the same shape.
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    private final TransactionRefGenerator refGenerator;

    public ApiExceptionHandler(TransactionRefGenerator refGenerator) {
        this.refGenerator = refGenerator;
    }

    @ExceptionHandler(InvalidRequestException.class)
    ResponseEntity<ErrorResponse> invalidRequest(InvalidRequestException e, HttpServletRequest request) {
        return error(request, HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Request validation failed",
                RejectType.HARD, e.errors());
    }

    // Broken JSON never reaches the controller, so work out the ref from the headers here.
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ErrorResponse> unreadableBody(HttpMessageNotReadableException e, HttpServletRequest request) {
        String key = request.getHeader(DepositController.IDEMPOTENCY_KEY);
        String clientId = request.getHeader(DepositController.CLIENT_ID);
        if (StringUtils.hasText(key) && StringUtils.hasText(clientId)) {
            RequestLogFilter.transactionRef(request, refGenerator.generate(clientId, key));
        }
        return error(request, HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Request body could not be read",
                RejectType.HARD, List.of());
    }

    @ExceptionHandler(DepositNotFoundException.class)
    ResponseEntity<ErrorResponse> notFound(DepositNotFoundException e, HttpServletRequest request) {
        return error(request, HttpStatus.NOT_FOUND, "NOT_FOUND", "No deposit found for this transaction reference",
                RejectType.HARD, List.of());
    }

    @ExceptionHandler(BankUnavailableException.class)
    ResponseEntity<ErrorResponse> bankUnavailable(BankUnavailableException e, HttpServletRequest request) {
        return error(request, HttpStatus.SERVICE_UNAVAILABLE, "BANK_UNAVAILABLE", "Bank system is unavailable",
                RejectType.SOFT, List.of());
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ErrorResponse> unexpected(Exception e, HttpServletRequest request) {
        // Spring's own errors (unknown path, wrong method, ...) already know their status code.
        if (e instanceof org.springframework.web.ErrorResponse springError) {
            HttpStatusCode status = springError.getStatusCode();
            HttpStatus known = HttpStatus.resolve(status.value());
            String reasonCode = known != null ? known.name() : "REQUEST_REJECTED";
            return error(request, status, reasonCode, e.getMessage(), RejectType.HARD, List.of());
        }

        log.error("Unexpected error for transactionRef={}", RequestLogFilter.transactionRef(request), e);
        return error(request, HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "Something went wrong",
                RejectType.SOFT, List.of());
    }

    private static ResponseEntity<ErrorResponse> error(HttpServletRequest request, HttpStatusCode status,
                                                       String reasonCode, String message,
                                                       RejectType rejectType,
                                                       List<ErrorResponse.FieldError> errors) {
        RequestLogFilter.outcome(request, reasonCode);
        ErrorResponse body = new ErrorResponse(reasonCode, message, rejectType,
                RequestLogFilter.transactionRef(request), errors);
        return ResponseEntity.status(status).body(body);
    }
}
