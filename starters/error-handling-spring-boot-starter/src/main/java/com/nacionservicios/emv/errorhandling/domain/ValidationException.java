package com.nacionservicios.emv.errorhandling.domain;

import com.nacionservicios.emv.errorhandling.errors.CommonErrorCodes;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Errores de validación de campo/objeto, para responder 422 con detalle por campo. */
public final class ValidationException extends BaseDomainException {

    private final Map<String, String> fieldErrors;
    private final List<String> globalErrors;

    private ValidationException(Builder builder) {
        super(builder);
        this.fieldErrors = builder.fieldErrors;
        this.globalErrors = builder.globalErrors;
    }

    public Map<String, String> fieldErrors() {
        return fieldErrors;
    }

    public List<String> globalErrors() {
        return globalErrors;
    }

    public static ValidationException fromBindingResult(BindingResult bindingResult) {
        Map<String, String> fields = bindingResult.getFieldErrors().stream()
                .collect(Collectors.toMap(
                        FieldError::getField,
                        fe -> fe.getDefaultMessage() != null ? fe.getDefaultMessage() : "inválido",
                        (a, b) -> a,
                        LinkedHashMap::new));
        List<String> globals = bindingResult.getGlobalErrors().stream()
                .map(ObjectError::getDefaultMessage)
                .toList();
        return builder()
                .errorCode(CommonErrorCodes.VALIDATION_ERROR)
                .fieldErrors(fields)
                .globalErrors(globals)
                .build();
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder extends BaseDomainException.Builder<Builder> {
        private Map<String, String> fieldErrors = Map.of();
        private List<String> globalErrors = List.of();

        public Builder fieldErrors(Map<String, String> fieldErrors) {
            this.fieldErrors = fieldErrors;
            return this;
        }

        public Builder globalErrors(List<String> globalErrors) {
            this.globalErrors = globalErrors;
            return this;
        }

        @Override
        protected Builder self() {
            return this;
        }

        @Override
        protected ValidationException doBuild() {
            return new ValidationException(this);
        }

        @Override
        public ValidationException build() {
            return (ValidationException) super.build();
        }
    }
}
