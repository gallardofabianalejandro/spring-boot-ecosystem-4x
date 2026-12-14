package com.nacionservicios.emv.errorhandling.errors;

import com.nacionservicios.emv.errorhandling.domain.ErrorCode;
import org.springframework.http.HttpStatus;

/**
 * Interface de constantes reutilizable entre dominios (patrón "constant
 * interface" del starter 3.x, conservado). Consolida los códigos genéricos
 * que hoy accounts, cards y loans redefinen cada uno por su lado
 * ({@code CUSTOMER_NOT_FOUND}, {@code ACCOUNT_NOT_FOUND}, ...) — extender con
 * una interface propia por dominio en vez de copiar estas constantes.
 */
public interface CommonErrorCodes {

    ErrorCode RESOURCE_NOT_FOUND = ErrorCode.of("RESOURCE_NOT_FOUND", "El recurso solicitado no existe", HttpStatus.NOT_FOUND);
    ErrorCode BAD_REQUEST = ErrorCode.of("BAD_REQUEST", "La peticion es invalida", HttpStatus.BAD_REQUEST);
    ErrorCode VALIDATION_ERROR = ErrorCode.of("VALIDATION_ERROR", "Los datos enviados no son válidos", HttpStatus.UNPROCESSABLE_ENTITY);
    ErrorCode UNAUTHORIZED = ErrorCode.of("UNAUTHORIZED", "Credenciales inválidas o ausentes", HttpStatus.UNAUTHORIZED);
    ErrorCode FORBIDDEN = ErrorCode.of("FORBIDDEN", "No autorizado para esta operación", HttpStatus.FORBIDDEN);
    ErrorCode CONFLICT = ErrorCode.of("CONFLICT", "El recurso ya existe o está en conflicto", HttpStatus.CONFLICT);
    ErrorCode IDEMPOTENCY_KEY_REUSED = ErrorCode.of("IDEMPOTENCY_KEY_REUSED", "La clave de idempotencia ya se uso con otro contenido", HttpStatus.UNPROCESSABLE_ENTITY);
    ErrorCode IDEMPOTENCY_KEY_MISSING = ErrorCode.of("IDEMPOTENCY_KEY_MISSING", "Falta la clave de idempotencia", HttpStatus.BAD_REQUEST);
    ErrorCode REQUEST_IN_PROGRESS = ErrorCode.of("REQUEST_IN_PROGRESS", "Ya hay una solicitud en curso con esa clave de idempotencia", HttpStatus.CONFLICT);
    ErrorCode INTERNAL_SERVER_ERROR = ErrorCode.of("INTERNAL_SERVER_ERROR", "Error interno inesperado", HttpStatus.INTERNAL_SERVER_ERROR);
    ErrorCode DEPENDENCY_UNAVAILABLE = ErrorCode.of("DEPENDENCY_UNAVAILABLE", "Un servicio del que depende la operacion no esta disponible", HttpStatus.SERVICE_UNAVAILABLE);

    // Genéricos de dominio de negocio — reemplazan los duplicados en accounts/cards/loans.
    ErrorCode CUSTOMER_NOT_FOUND = ErrorCode.of("CUSTOMER_NOT_FOUND", "El cliente no existe", HttpStatus.NOT_FOUND);
    ErrorCode CUSTOMER_ALREADY_EXISTS = ErrorCode.of("CUSTOMER_ALREADY_EXISTS", "El cliente ya existe", HttpStatus.CONFLICT);
    ErrorCode ACCOUNT_NOT_FOUND = ErrorCode.of("ACCOUNT_NOT_FOUND", "La cuenta no existe", HttpStatus.NOT_FOUND);
}
