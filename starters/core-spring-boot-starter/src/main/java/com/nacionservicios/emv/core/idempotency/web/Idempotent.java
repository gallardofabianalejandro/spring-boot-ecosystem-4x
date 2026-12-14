package com.nacionservicios.emv.core.idempotency.web;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marca un metodo de controlador MVC para ejecutarlo una sola vez por {@code Idempotency-Key}: el reintento con la
 * misma clave y mismo contenido devuelve la respuesta guardada. Requiere un bean {@code IdempotentExecutor}.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Idempotent {

    /** Si es true (default) el pedido sin header falla con 400; si es false se ejecuta normal. */
    boolean required() default true;
}
