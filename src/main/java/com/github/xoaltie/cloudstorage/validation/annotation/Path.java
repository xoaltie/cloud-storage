package com.github.xoaltie.cloudstorage.validation.annotation;

import jakarta.validation.Constraint;
import jakarta.validation.OverridesAttribute;
import jakarta.validation.Payload;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import static java.lang.annotation.ElementType.*;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

/**
 * Regexp ограничивает входную строку по следующим параметрам:
 * - строка из 1 символа это "/"
 * - строка длиннее 1 символа не начинается с "/"
 * - длина одного сегмента от 1 до 255 символов
 * - запрещены символы <>:"/\|?*
 * - строка заканчивается необязательным "/"
 */
@Size(min = 1, max = 1000)
@Pattern(regexp = "^(?:/|[^<>:\"/\\\\|?*]{1,255}(?:/[^<>:\"/\\\\|?*]{1,255})*/?)$")
@Target({METHOD, FIELD, ANNOTATION_TYPE, TYPE_USE})
@Retention(RUNTIME)
@Constraint(validatedBy = {})
@Documented
public @interface Path {
    @OverridesAttribute(constraint = Pattern.class, name = "message")
    String message() default "must be '/' or slash-separated segments (1-255 characters each) without a leading '/' or characters <>:\"/|?*";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
