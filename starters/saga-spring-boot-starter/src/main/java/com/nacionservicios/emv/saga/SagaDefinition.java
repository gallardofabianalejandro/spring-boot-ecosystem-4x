package com.nacionservicios.emv.saga;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Definicion declarativa de una saga: pasos en orden, con su compensacion. El pivote es el primer paso cuyo exito no se
 * puede deshacer: antes de el se compensa, despues solo se reintenta hasta completar.
 */
public final class SagaDefinition<D> {

    private final String type;
    private final Class<D> dataType;
    private final List<SagaStep<D>> steps;
    private final int pivotIndex;

    private SagaDefinition(String type, Class<D> dataType, List<SagaStep<D>> steps, int pivotIndex) {
        this.type = type;
        this.dataType = dataType;
        this.steps = List.copyOf(steps);
        this.pivotIndex = pivotIndex;
    }

    public static <D> Builder<D> named(String type, Class<D> dataType) {
        return new Builder<>(type, dataType);
    }

    public String type() {
        return type;
    }

    public Class<D> dataType() {
        return dataType;
    }

    public List<SagaStep<D>> steps() {
        return steps;
    }

    /** Indice del pivote, o -1 si no hay (todos los pasos son compensables). */
    public int pivotIndex() {
        return pivotIndex;
    }

    public static final class Builder<D> {

        private final String type;
        private final Class<D> dataType;
        private final List<SagaStep<D>> steps = new ArrayList<>();
        private final Set<String> names = new HashSet<>();
        private int pivotIndex = -1;

        private Builder(String type, Class<D> dataType) {
            this.type = type;
            this.dataType = dataType;
        }

        /** Paso compensable (antes del pivote). */
        public Builder<D> step(String name, Function<SagaContext<D>, D> action, Consumer<SagaContext<D>> compensation) {
            if (compensation == null) {
                throw new IllegalArgumentException("El paso " + name + " necesita compensacion; sin ella usa pivot() o retryable()");
            }
            requireBeforePivot(name);
            return add(new SagaStep<>(name, action, compensation, null));
        }

        /** Paso sin compensacion que no se puede deshacer: su exito marca el punto de no retorno. Como mucho uno. */
        public Builder<D> pivot(String name, Function<SagaContext<D>, D> action) {
            requireBeforePivot(name);
            pivotIndex = steps.size();
            return add(new SagaStep<>(name, action, null, null));
        }

        /** Paso posterior al pivote: se reintenta hasta completar, no se compensa. */
        public Builder<D> retryable(String name, Function<SagaContext<D>, D> action) {
            if (pivotIndex < 0) {
                throw new IllegalArgumentException("retryable(" + name + ") va despues de pivot()");
            }
            return add(new SagaStep<>(name, action, null, null));
        }

        /** Paso que espera una senal (por ejemplo la confirmacion de un pago); si vence el plazo, la saga compensa. */
        public Builder<D> awaits(String name, Duration timeout, Consumer<SagaContext<D>> compensation) {
            if (timeout == null || timeout.isZero() || timeout.isNegative()) {
                throw new IllegalArgumentException("El plazo de " + name + " debe ser positivo");
            }
            requireBeforePivot(name);
            return add(new SagaStep<>(name, null, compensation, timeout));
        }

        public SagaDefinition<D> build() {
            if (steps.isEmpty()) {
                throw new IllegalStateException("La saga " + type + " no tiene pasos");
            }
            return new SagaDefinition<>(type, dataType, steps, pivotIndex);
        }

        private void requireBeforePivot(String name) {
            if (pivotIndex >= 0) {
                throw new IllegalArgumentException("Despues del pivote solo se permite retryable(): " + name);
            }
        }

        private Builder<D> add(SagaStep<D> step) {
            if (!names.add(step.name())) {
                throw new IllegalArgumentException("Paso repetido: " + step.name());
            }
            steps.add(step);
            return this;
        }
    }
}
