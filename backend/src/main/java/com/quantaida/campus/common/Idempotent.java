package com.quantaida.campus.common;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** 幂等键：请求头 X-Idempotency-Key 相同且未过期时直接返回首次结果，防止重复提交。 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Idempotent {
    /** 业务场景，如 repair-submit / errand-grab */
    String value() default "";

    /** 结果保留分钟数 */
    int minutes() default 10;
}
