package com.quantaida.campus.common;

import java.util.regex.Pattern;

public final class MaskUtils {
    private static final Pattern PHONE = Pattern.compile("(1[3-9]\\d)\\d{4}(\\d{4})");

    private MaskUtils() {
    }

    /** 手机号中间四位打码：138****1234 */
    public static String maskPhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return "";
        }
        String p = phone.trim();
        if (p.length() >= 7) {
            return p.substring(0, 3) + "****" + p.substring(p.length() - 4);
        }
        return p.charAt(0) + "****";
    }

    public static String maskPhoneInText(String text) {
        if (text == null) {
            return null;
        }
        return PHONE.matcher(text).replaceAll("$1****$2");
    }

    /** 姓名只保留姓氏 */
    public static String maskName(String name) {
        if (name == null || name.isBlank()) {
            return "";
        }
        String n = name.trim();
        return n.length() <= 1 ? "*" : n.charAt(0) + "**";
    }

    /** 证件号仅保留后四位 */
    public static String maskCert(String cert) {
        if (cert == null || cert.isBlank()) {
            return "";
        }
        String c = cert.trim();
        return c.length() <= 4 ? "****" : "****" + c.substring(c.length() - 4);
    }

    /** 密钥类掩码：保留前 4 位与后 4 位，过短则全部掩码 */
    public static String maskKey(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        String v = value.trim();
        if (v.length() <= 8) {
            return "****";
        }
        return v.substring(0, 4) + "****" + v.substring(v.length() - 4);
    }

    public static String maskMiddle(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        String v = value.trim();
        if (v.length() <= 8) {
            return "****";
        }
        return v.substring(0, 4) + "****" + v.substring(v.length() - 4);
    }
}
