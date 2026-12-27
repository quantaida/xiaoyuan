package com.quantaida.campus.common;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ThreadLocalRandom;

public final class BizNo {
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyMMddHHmmss");

    private BizNo() {
    }

    public static String gen(String prefix) {
        return prefix + LocalDateTime.now().format(FMT) + String.format("%04d", ThreadLocalRandom.current().nextInt(10000));
    }
}
