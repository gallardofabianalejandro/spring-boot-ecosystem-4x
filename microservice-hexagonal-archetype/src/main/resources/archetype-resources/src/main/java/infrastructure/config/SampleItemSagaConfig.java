package ${package}.infrastructure.config;

import com.nacionservicios.emv.saga.SagaDefinition;
import com.nacionservicios.emv.saga.SagaStepFailedException;
import ${package}.domain.exception.SampleItemAlreadyExistsException;
import ${package}.domain.exception.SampleItemNotFoundException;
import ${package}.domain.model.SampleItemData;
import ${package}.domain.port.in.CreateSampleItemUseCase;
import ${package}.domain.port.in.DeleteSampleItemUseCase;
import java.math.BigDecimal;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Ejemplo de saga -- reemplazar por las del negocio. Dos pasos sobre SampleItem: crear el item (con compensacion que lo
 * borra) y validar el limite de cantidad; si el segundo falla, la saga compensa el primero. Arranque:
 * {@code orchestrator.start(sagaDefinition, businessKey, new Data(...))}, idempotente por (tipo, businessKey).
 */
@Configuration
public class SampleItemSagaConfig {

    public static final String TYPE = "sample-item-onboarding";
    public static final int MAX_QUANTITY = 1000;

    /** Datos de la saga: se guardan como JSON en saga_instances y cada paso devuelve la version nueva. */
    public record Data(String name, int quantity, BigDecimal price, @Nullable UUID itemId) {

        Data withItemId(UUID id) {
            return new Data(name, quantity, price, id);
        }
    }

    @Bean
    SagaDefinition<Data> sampleItemOnboardingSaga(CreateSampleItemUseCase create, DeleteSampleItemUseCase delete) {
        return SagaDefinition.named(TYPE, Data.class)
                .step("create-item", ctx -> {
                    var data = ctx.data();
                    try {
                        return data.withItemId(create.create(new SampleItemData(data.name(), null, data.quantity(), data.price())).id());
                    } catch (SampleItemAlreadyExistsException e) {
                        throw new SagaStepFailedException(e.getMessage());
                    }
                }, ctx -> {
                    var itemId = ctx.data().itemId();
                    if (itemId != null) {
                        try {
                            delete.delete(itemId);
                        } catch (SampleItemNotFoundException _) {
                            // ya borrado por una ejecucion anterior de la compensacion
                        }
                    }
                })
                .step("check-quantity-limit", ctx -> {
                    if (ctx.data().quantity() > MAX_QUANTITY) {
                        throw new SagaStepFailedException("quantity supera el limite de " + MAX_QUANTITY);
                    }
                    return ctx.data();
                }, ctx -> { })
                .build();
    }
}
