package com.nacionservicios.emv.security.autoconfigure;

import org.springframework.context.annotation.Conditional;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Activa el componente solo si {@code app.infra.security.mode} coincide (por defecto, api-key). */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
@Documented
@Conditional(OnSecurityModeCondition.class)
public @interface ConditionalOnSecurityMode {

    SecurityProperties.Mode value();
}
