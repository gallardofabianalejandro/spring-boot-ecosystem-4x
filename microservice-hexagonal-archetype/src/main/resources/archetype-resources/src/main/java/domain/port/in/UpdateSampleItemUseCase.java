package ${package}.domain.port.in;

import ${package}.domain.model.SampleItem;
import ${package}.domain.model.SampleItemData;
import java.util.UUID;

public interface UpdateSampleItemUseCase {

    SampleItem update(UUID id, SampleItemData data);
}
