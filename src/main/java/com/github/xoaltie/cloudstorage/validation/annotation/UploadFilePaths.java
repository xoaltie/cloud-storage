package com.github.xoaltie.cloudstorage.validation.annotation;

import com.github.xoaltie.cloudstorage.validation.validator.UploadFilePathsValidator;
import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

@Constraint(validatedBy = UploadFilePathsValidator.class)
@Retention(RUNTIME)
@Target(FIELD)
@Documented
public @interface UploadFilePaths {
    String message() default "must be between 1 and 1000 characters long, must not start or end with '/', must not contain any of the characters <>:\"/|?*, and each segment must not exceed 255 characters";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
