package com.vandan.fixeddeposit.api;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Writes exactly one line per /v1 request: transactionRef, outcome and time taken.
 * Bodies are never logged, so the account number can't end up here.
 */
@Component
public class RequestLogFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RequestLogFilter.class);

    private static final String TRANSACTION_REF = RequestLogFilter.class.getName() + ".transactionRef";
    private static final String OUTCOME = RequestLogFilter.class.getName() + ".outcome";

    static void transactionRef(HttpServletRequest request, String transactionRef) {
        request.setAttribute(TRANSACTION_REF, transactionRef);
    }

    static String transactionRef(HttpServletRequest request) {
        return (String) request.getAttribute(TRANSACTION_REF);
    }

    static void outcome(HttpServletRequest request, String outcome) {
        request.setAttribute(OUTCOME, outcome);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/v1/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long start = System.nanoTime();
        try {
            chain.doFilter(request, response);
        } finally {
            long tookMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
            Object outcome = request.getAttribute(OUTCOME);
            log.info("{} {} transactionRef={} outcome={} httpStatus={} tookMs={}",
                    request.getMethod(),
                    request.getRequestURI(),
                    transactionRef(request),
                    outcome != null ? outcome : "UNKNOWN",
                    response.getStatus(),
                    tookMs);
        }
    }
}
