package com.example.ai.example;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Example annotation used to declare the max retry count for a given test
 * method, consumed by {@link SmartRetryAnalyzer}. Adapt this to however your
 * own framework already expresses "retries allowed for this test".
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface MaxRetryCount {
    int value() default 0;
}

