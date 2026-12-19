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
 * - запрещены символы <>:"/\|?*
 */
@Size(min = 1, max = 255)
@Pattern(regexp = "^[^<>:\"/\\\\|?*]+$")
@Target({METHOD, FIELD, ANNOTATION_TYPE, TYPE_USE})
@Retention(RUNTIME)
@Constraint(validatedBy = {})
@Documented
public @interface PathSegment {
    @OverridesAttribute(constraint = Pattern.class, name = "message")
    String message() default "must not contain characters <>:\"/|?*";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
