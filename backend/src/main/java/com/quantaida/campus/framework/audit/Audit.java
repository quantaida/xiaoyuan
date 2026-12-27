package com.quantaida.campus.framework.audit;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Audit {
    /** 模块名（业务术语） */
    String module();

    /** 动作（业务术语） */
    String action();

    /** 是否平台审计（平台端操作写 platform_audit） */
    boolean platform() default false;
}
