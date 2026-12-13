package org.chenile.service.registry.policytest;

import org.chenile.core.annotation.ChenileAnnotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * A policy annotation used only by the tests. Because it carries {@link ChenileAnnotation}, Chenile captures it on
 * the service or operation definition, and the registry publishes it as a policy.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
@ChenileAnnotation
public @interface RateLimit {
    int perMinute();
    int burst() default 0;
    Scope scope() default Scope.TENANT;
    String[] tiers() default {};

    enum Scope { TENANT, USER, GLOBAL }
}
