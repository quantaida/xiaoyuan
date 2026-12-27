package com.quantaida.campus.common;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TermValidatorTest {

    @Test
    void acceptsBusinessChineseTerms() {
        assertTrue(TermValidator.isValid("待派单"));
        assertTrue(TermValidator.isValid("已验收"));
        assertTrue(TermValidator.isValid("维修中"));
        assertTrue(TermValidator.isValid("场馆类型"));
        assertTrue(TermValidator.isValid("其他"));
    }

    @Test
    void rejectsPureEnglishNumericAndLetterClasses() {
        assertFalse(TermValidator.isValid("pending"));
        assertFalse(TermValidator.isValid("PENDING"));
        assertFalse(TermValidator.isValid("12345"));
        assertFalse(TermValidator.isValid("A类"));
        assertFalse(TermValidator.isValid("B类"));
        assertFalse(TermValidator.isValid("A"));
        assertFalse(TermValidator.isValid("AB"));
        assertFalse(TermValidator.isValid("wds"));
    }

    @Test
    void rejectsEnglishTranslationMixedIntoChinese() {
        assertFalse(TermValidator.isValid("Pending待处理"));
        assertFalse(TermValidator.isValid("已完成 done"));
        assertFalse(TermValidator.isValid("cancel取消"));
    }

    @Test
    void rejectsBlankOrOverlongTerms() {
        assertFalse(TermValidator.isValid(null));
        assertFalse(TermValidator.isValid(""));
        assertFalse(TermValidator.isValid("   "));
        assertFalse(TermValidator.isValid("待".repeat(31)));
    }

    @Test
    void requireValidThrowsBusinessMessage() {
        BizException ex = assertThrows(BizException.class, () -> TermValidator.requireValid("pending", "状态名称"));
        assertTrue(ex.getMessage().contains("业务术语"));
        assertDoesNotThrow(() -> TermValidator.requireValid("待审核", "状态名称"));
    }
}
