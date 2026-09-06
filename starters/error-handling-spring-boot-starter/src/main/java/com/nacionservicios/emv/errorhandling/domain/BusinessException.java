package com.nacionservicios.emv.errorhandling.domain;

import com.nacionservicios.emv.errorhandling.errors.CommonErrorCodes;

/** Excepción de negocio genérica — usar {@link #builder()} o los factories heredados de dominios previos. */
public final class BusinessException extends BaseDomainException {

    private BusinessException(Builder builder) {
        super(builder);
    }

    public static Builder builder() {
        return new Builder();
    }

    public static BusinessException customerAlreadyExists(String detail) {
        return builder().errorCode(CommonErrorCodes.CUSTOMER_ALREADY_EXISTS).message(detail).build();
    }

    public static BusinessException customerNotFound(String detail) {
        return builder().errorCode(CommonErrorCodes.CUSTOMER_NOT_FOUND).message(detail).build();
    }

    public static final class Builder extends BaseDomainException.Builder<Builder> {
        @Override
        protected Builder self() {
            return this;
        }

        @Override
        protected BusinessException doBuild() {
            return new BusinessException(this);
        }

        @Override
        public BusinessException build() {
            return (BusinessException) super.build();
        }
    }
}
