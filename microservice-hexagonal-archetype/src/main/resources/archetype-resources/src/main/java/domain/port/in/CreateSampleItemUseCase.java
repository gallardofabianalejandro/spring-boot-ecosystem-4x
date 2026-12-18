package ${package}.domain.port.in;

import ${package}.domain.model.SampleItem;
import ${package}.domain.model.SampleItemData;
import java.util.UUID;

public interface CreateSampleItemUseCase {

    SampleItem create(SampleItemData data);

    /** Alta repetible: la misma clave con los mismos datos devuelve el item ya creado. */
    SampleItem createOnce(SampleItemData data, UUID idempotencyKey);
}
