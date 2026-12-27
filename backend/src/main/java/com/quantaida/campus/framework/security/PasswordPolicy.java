package com.quantaida.campus.framework.security;

import com.quantaida.campus.common.BizException;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 密码策略：≥ 8 位，大小写 / 数字 / 符号至少三类，不含账号名与连续 3 位重复。 */
@Component
public class PasswordPolicy {
    private static final String UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final String LOWER = "abcdefghijkmnpqrstuvwxyz";
    private static final String DIGIT = "23456789";
    private static final String SYMBOL = "@#$%&*!?";
    private static final SecureRandom RANDOM = new SecureRandom();

    public void validate(String password, String username) {
        if (password == null || password.length() < 8 || password.length() > 32) {
            throw BizException.of("密码长度需为 8 到 32 位");
        }
        if (password.chars().anyMatch(Character::isWhitespace)) {
            throw BizException.of("密码不能包含空格");
        }
        int kinds = 0;
        if (password.chars().anyMatch(Character::isUpperCase)) kinds++;
        if (password.chars().anyMatch(Character::isLowerCase)) kinds++;
        if (password.chars().anyMatch(Character::isDigit)) kinds++;
        if (password.chars().anyMatch(c -> !Character.isLetterOrDigit(c))) kinds++;
        if (kinds < 3) {
            throw BizException.of("密码需包含大写字母、小写字母、数字、符号中的至少三类");
        }
        if (username != null && password.toLowerCase().contains(username.toLowerCase())) {
            throw BizException.of("密码不能包含账号名");
        }
        for (int i = 0; i + 2 < password.length(); i++) {
            char a = password.charAt(i);
            if (a == password.charAt(i + 1) && a == password.charAt(i + 2)) {
                throw BizException.of("密码不能包含连续 3 位重复字符");
            }
        }
    }

    public String generateRandom(int length) {
        List<Character> chars = new ArrayList<>();
        chars.add(pick(UPPER));
        chars.add(pick(LOWER));
        chars.add(pick(DIGIT));
        chars.add(pick(SYMBOL));
        String all = UPPER + LOWER + DIGIT + SYMBOL;
        while (chars.size() < length) {
            chars.add(pick(all));
        }
        Collections.shuffle(chars, RANDOM);
        StringBuilder sb = new StringBuilder();
        chars.forEach(sb::append);
        return sb.toString();
    }

    private char pick(String source) {
        return source.charAt(RANDOM.nextInt(source.length()));
    }
}
