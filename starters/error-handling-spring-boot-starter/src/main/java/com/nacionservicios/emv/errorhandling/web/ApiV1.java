package com.nacionservicios.emv.errorhandling.web;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Marca los controllers de la API v1: los handlers de errores de la API (este starter y los de cada modulo) se aplican solo a ellos. */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface ApiV1 {}
