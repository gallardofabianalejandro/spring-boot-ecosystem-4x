package com.nacionservicios.emv.errorhandling.domain;

/** Raíz de la jerarquía de excepciones de dominio del ecosistema. */
public abstract class BaseDomainException extends RuntimeException {

    private final ErrorCode errorCode;

    protected BaseDomainException(Builder<?> builder) {
        super(builder.message != null ? builder.message : builder.errorCode.defaultMessage(), builder.cause);
        this.errorCode = builder.errorCode;
    }

    public ErrorCode errorCode() {
        return errorCode;
    }

    public abstract static class Builder<B extends Builder<B>> {
        private ErrorCode errorCode;
        private String message;
        private Throwable cause;

        public B errorCode(ErrorCode errorCode) {
            this.errorCode = errorCode;
            return self();
        }

        public B message(String message) {
            this.message = message;
            return self();
        }

        public B cause(Throwable cause) {
            this.cause = cause;
            return self();
        }

        protected abstract B self();

        protected abstract BaseDomainException doBuild();

        public BaseDomainException build() {
            if (errorCode == null) {
                throw new IllegalStateException("errorCode es obligatorio");
            }
            return doBuild();
        }
    }
}
