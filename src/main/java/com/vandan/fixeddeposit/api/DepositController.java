package com.vandan.fixeddeposit.api;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.vandan.fixeddeposit.service.DepositResponse;
import com.vandan.fixeddeposit.service.DepositService;
import com.vandan.fixeddeposit.service.DepositStatus;
import com.vandan.fixeddeposit.service.TransactionRefGenerator;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/v1/deposits")
public class DepositController {

    static final String IDEMPOTENCY_KEY = "Idempotency-Key";
    static final String CLIENT_ID = "X-Client-Id";

    private final DepositService depositService;
    private final DepositRequestValidator validator;
    private final TransactionRefGenerator refGenerator;

    public DepositController(DepositService depositService,
                             DepositRequestValidator validator,
                             TransactionRefGenerator refGenerator) {
        this.depositService = depositService;
        this.validator = validator;
        this.refGenerator = refGenerator;
    }

    // Headers and body are optional at the Spring level so we can report every missing piece together.
    @PostMapping
    public ResponseEntity<DepositResponse> createDeposit(
            @RequestHeader(value = IDEMPOTENCY_KEY, required = false) String idempotencyKey,
            @RequestHeader(value = CLIENT_ID, required = false) String clientId,
            @RequestBody(required = false) DepositRequest request,
            HttpServletRequest httpRequest) {

        if (StringUtils.hasText(idempotencyKey) && StringUtils.hasText(clientId)) {
            RequestLogFilter.transactionRef(httpRequest, refGenerator.generate(clientId, idempotencyKey));
        }

        List<ErrorResponse.FieldError> errors = validator.validate(idempotencyKey, clientId, request);
        if (!errors.isEmpty()) {
            throw new InvalidRequestException(errors);
        }

        DepositResponse response = depositService.openDeposit(RequestLogFilter.transactionRef(httpRequest), request);
        RequestLogFilter.outcome(httpRequest, response.status().name());

        HttpStatus status = response.status() == DepositStatus.PENDING ? HttpStatus.ACCEPTED : HttpStatus.OK;
        return ResponseEntity.status(status).body(response);
    }

    @GetMapping("/{transactionRef}")
    public DepositResponse getDeposit(@PathVariable String transactionRef, HttpServletRequest httpRequest) {
        RequestLogFilter.transactionRef(httpRequest, transactionRef);

        DepositResponse response = depositService.getDeposit(transactionRef);
        RequestLogFilter.outcome(httpRequest, response.status().name());
        return response;
    }
}
