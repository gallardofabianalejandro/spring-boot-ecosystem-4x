package com.nacionservicios.emv.errorhandling.domain;

import com.nacionservicios.emv.errorhandling.errors.CommonErrorCodes;

/** Peticion invalida (HTTP 400): parametros fuera de rango, combinaciones imposibles, etc. */
public final class BadRequestException extends BaseDomainException {

    private BadRequestException(Builder builder) {
        super(builder);
    }

    public static BadRequestException of(String detail) {
        return builder().errorCode(CommonErrorCodes.BAD_REQUEST).message(detail).build();
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder extends BaseDomainException.Builder<Builder> {

        @Override
        protected Builder self() {
            return this;
        }

        @Override
        protected BadRequestException doBuild() {
            return new BadRequestException(this);
        }

        @Override
        public BadRequestException build() {
            return (BadRequestException) super.build();
        }
    }
}
