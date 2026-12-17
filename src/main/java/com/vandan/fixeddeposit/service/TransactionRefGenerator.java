package com.vandan.fixeddeposit.service;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.springframework.stereotype.Component;

/**
 * Same client + same idempotency key always gives the same bank reference,
 * which is what makes retries safe without storing anything.
 */
@Component
public class TransactionRefGenerator {

    private static final String PREFIX = "FD";
    private static final int HEX_CHARS = 18;

    public String generate(String clientId, String idempotencyKey) {
        String name = clientId + ":" + idempotencyKey;
        // nameUUIDFromBytes is a version 3 (MD5) name-based UUID
        String hex = UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8))
                .toString()
                .replace("-", "");
        return PREFIX + hex.substring(0, HEX_CHARS);
    }
}
