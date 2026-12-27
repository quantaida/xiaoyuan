package com.quantaida.campus.common;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MaskUtilsTest {

    @Test
    void masksPhoneMiddleFour() {
        assertEquals("138****8000", MaskUtils.maskPhone("13800138000"));
        assertEquals("", MaskUtils.maskPhone(""));
        assertEquals("1****", MaskUtils.maskPhone("123"));
    }

    @Test
    void masksPhonesInsideText() {
        assertEquals("联系人 139****5678 请回电 0571-88880001", MaskUtils.maskPhoneInText("联系人 13912345678 请回电 0571-88880001"));
    }

    @Test
    void masksNameAndCertificate() {
        assertEquals("张**", MaskUtils.maskName("张三丰"));
        assertEquals("*", MaskUtils.maskName("张"));
        assertEquals("****1234", MaskUtils.maskCert("330102199001011234"));
        assertEquals("****", MaskUtils.maskCert("123"));
    }

    @Test
    void masksKeysKeepingHeadAndTailOnlyForLongValues() {
        assertEquals("****", MaskUtils.maskKey("12345678"));
        assertEquals("abcd****wxyz", MaskUtils.maskKey("abcdefghijklwxyz"));
        assertEquals("", MaskUtils.maskKey(null));
    }
}
