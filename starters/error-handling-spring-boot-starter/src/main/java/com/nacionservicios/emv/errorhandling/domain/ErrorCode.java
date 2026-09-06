package com.nacionservicios.emv.errorhandling.domain;

import org.springframework.http.HttpStatus;

/** Código de error de dominio: identificador estable + mensaje default + status HTTP asociado. */
public record ErrorCode(String code, String defaultMessage, HttpStatus httpStatus) {

    public static ErrorCode of(String code, String defaultMessage, HttpStatus httpStatus) {
        return new ErrorCode(code, defaultMessage, httpStatus);
    }

    public static ErrorCode of(String code, String defaultMessage) {
        return new ErrorCode(code, defaultMessage, HttpStatus.INTERNAL_SERVER_ERROR);
    }
}
