package com.quantaida.campus.framework.security;

import com.quantaida.campus.common.BizException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PasswordPolicyTest {
    private final PasswordPolicy policy = new PasswordPolicy();

    @Test
    void acceptsStrongPassword() {
        assertDoesNotThrow(() -> policy.validate("Campus@2026", "admin"));
        assertDoesNotThrow(() -> policy.validate("Xy9#Zx7!", "student01"));
    }

    @Test
    void rejectsTooShortOrTooLongOrWhitespace() {
        assertThrows(BizException.class, () -> policy.validate("Ab1!aaa", "admin"));
        assertThrows(BizException.class, () -> policy.validate("Ab1!" + "a".repeat(30), "admin"));
        assertThrows(BizException.class, () -> policy.validate("Ab1! aaaa", "admin"));
    }

    @Test
    void rejectsLessThanThreeCharacterKinds() {
        assertThrows(BizException.class, () -> policy.validate("abcdefgh", "admin"));
        assertThrows(BizException.class, () -> policy.validate("abcdefg1", "admin"));
        assertThrows(BizException.class, () -> policy.validate("ABCDEFG1", "admin"));
    }

    @Test
    void rejectsUsernameInsidePassword() {
        BizException ex = assertThrows(BizException.class, () -> policy.validate("Xx@Admin2026", "admin"));
        assertTrue(ex.getMessage().contains("账号名"));
    }

    @Test
    void rejectsTripleRepeatedCharacters() {
        BizException ex = assertThrows(BizException.class, () -> policy.validate("Aa1!aaaB", "admin"));
        assertTrue(ex.getMessage().contains("连续 3 位重复"));
    }

    @Test
    void generatedPasswordAlwaysPassesPolicy() {
        for (int i = 0; i < 30; i++) {
            String pwd = policy.generateRandom(12);
            assertDoesNotThrow(() -> policy.validate(pwd, "system"));
        }
    }
}
