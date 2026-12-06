package com.interviewplatform.validation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

/** 8-72 characters with an upper-case letter, a lower-case letter, a digit and a special character. */
@Documented
@Constraint(validatedBy = StrongPasswordValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface StrongPassword {

    String message() default "Password must be 8-72 characters and include an upper-case letter, a lower-case letter, a digit and a special character.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
