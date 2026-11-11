package com.qilin.user.security;

import org.apache.commons.codec.digest.Md5Crypt;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PasswordHasherTest {

    private final PasswordHasher hasher = new PasswordHasher();

    @Test
    void bcryptRoundTripAndUpgradeDetection() {
        String hash = hasher.encode("safe-password");
        assertTrue(hasher.matches("safe-password", hash, null));
        assertFalse(hasher.matches("wrong-password", hash, null));
        assertFalse(hasher.needsUpgrade(hash));
    }

    @Test
    void legacyMd5CryptStillWorksAndIsMarkedForUpgrade() {
        String salt = "$1$legacy01";
        String hash = Md5Crypt.md5Crypt(
                "legacy-password".getBytes(StandardCharsets.UTF_8), salt);
        assertTrue(hasher.matches("legacy-password", hash, salt));
        assertFalse(hasher.matches("wrong-password", hash, salt));
        assertTrue(hasher.needsUpgrade(hash));
    }

    @Test
    void legacyPasswordsLongerThanBcryptLimitStillLogin() {
        String password = "legacy-" + "x".repeat(90);
        String salt = "$1$longpass";
        String hash = Md5Crypt.md5Crypt(
                password.getBytes(StandardCharsets.UTF_8), salt);
        assertTrue(hasher.matches(password, hash, salt));
        assertFalse(hasher.isBcryptInputSupported(password));
    }
}
