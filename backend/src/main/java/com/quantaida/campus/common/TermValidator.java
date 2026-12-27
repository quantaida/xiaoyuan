package com.quantaida.campus.common;

import java.util.Set;
import java.util.regex.Pattern;

/**
 * 业务术语校验：字典、状态等对外文案只允许业务中文术语，
 * 拦截纯英文、纯数字、A类/B类、英文直译与拼音缩写。
 */
public final class TermValidator {
    private static final Pattern HAS_CHINESE = Pattern.compile("[\\u4e00-\\u9fa5]");
    private static final Pattern PURE_NUMBER = Pattern.compile("^[\\d\\s\\-_.]+$");
    private static final Pattern LETTER_CLASS = Pattern.compile("^[A-Za-z][类区型级别]?$");
    private static final Pattern UPPER_ABBR = Pattern.compile("^[A-Z]{2,}$");
    private static final Set<String> ENGLISH_WORDS = Set.of(
            "pending", "paid", "normal", "canceled", "cancelled", "done", "closed", "open", "success",
            "failed", "error", "active", "inactive", "approved", "rejected", "processing", "hold", "finished");

    private TermValidator() {
    }

    public static boolean isValid(String term) {
        if (term == null) {
            return false;
        }
        String t = term.trim();
        if (t.isEmpty() || t.length() > 30) {
            return false;
        }
        if (PURE_NUMBER.matcher(t).matches()) {
            return false;
        }
        if (LETTER_CLASS.matcher(t).matches() || UPPER_ABBR.matcher(t).matches()) {
            return false;
        }
        if (!HAS_CHINESE.matcher(t).find()) {
            return false;
        }
        String lower = t.toLowerCase();
        if (ENGLISH_WORDS.contains(lower)) {
            return false;
        }
        // 英文直译常见形态：中文里夹英文单词（如 "Pending待处理"）
        if (Pattern.compile("[A-Za-z]{3,}").matcher(t).find()) {
            return false;
        }
        return true;
    }

    public static void requireValid(String term, String fieldName) {
        if (!isValid(term)) {
            throw BizException.of(fieldName + "只能使用业务术语，不能填写纯英文、纯数字、A类/B类或英文直译");
        }
    }
}
