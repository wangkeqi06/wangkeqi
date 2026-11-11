package com.qilin.user.security;

import org.apache.commons.codec.digest.Md5Crypt;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.regex.Pattern;

/**
 * Hashes new passwords with BCrypt while keeping legacy Md5Crypt users able
 * to log in once and transparently upgrade their stored hash.
 */
@Component
public class PasswordHasher {

    private static final Pattern BCRYPT_HASH = Pattern.compile("^\\$2[aby]\\$\\d{2}\\$.{53}$");
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(12);

    public String encode(String rawPassword) {
        if (!isBcryptInputSupported(rawPassword)) {
            throw new IllegalArgumentException("Password is empty or exceeds BCrypt's 72-byte limit");
        }
        return encoder.encode(rawPassword);
    }

    public boolean matches(String rawPassword, String storedHash, String legacySalt) {
        if (rawPassword == null || storedHash == null || storedHash.isBlank()) {
            return false;
        }
        if (!needsUpgrade(storedHash)) {
            if (!isBcryptInputSupported(rawPassword)) {
                return false;
            }
            return encoder.matches(rawPassword, storedHash);
        }
        if (legacySalt == null || legacySalt.isBlank()) {
            return false;
        }
        String legacyHash = Md5Crypt.md5Crypt(
                rawPassword.getBytes(StandardCharsets.UTF_8), legacySalt);
        return MessageDigest.isEqual(
                legacyHash.getBytes(StandardCharsets.UTF_8),
                storedHash.getBytes(StandardCharsets.UTF_8));
    }

    public boolean needsUpgrade(String storedHash) {
        return storedHash == null || !BCRYPT_HASH.matcher(storedHash).matches();
    }

    public boolean isBcryptInputSupported(String rawPassword) {
        return rawPassword != null
                && !rawPassword.isEmpty()
                && rawPassword.getBytes(StandardCharsets.UTF_8).length <= 72;
    }
}
