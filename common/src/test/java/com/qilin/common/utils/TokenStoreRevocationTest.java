package com.qilin.common.utils;

import org.junit.jupiter.api.Test;

import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TokenStoreRevocationTest {

    @Test
    void tokensIssuedBeforeRevocationAreRejectedButNewerTokensRemainValid() {
        long validAfter = 1_700_000_000L;
        assertTrue(TokenStore.isIssuedBefore(new Date((validAfter - 1) * 1000), String.valueOf(validAfter)));
        assertFalse(TokenStore.isIssuedBefore(new Date(validAfter * 1000), String.valueOf(validAfter)));
        assertFalse(TokenStore.isIssuedBefore(new Date((validAfter + 1) * 1000), String.valueOf(validAfter)));
    }
}
