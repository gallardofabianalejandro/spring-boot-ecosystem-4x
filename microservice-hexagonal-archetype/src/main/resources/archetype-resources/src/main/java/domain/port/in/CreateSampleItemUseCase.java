package ${package}.domain.port.in;

import ${package}.domain.model.SampleItem;
import ${package}.domain.model.SampleItemData;

public interface CreateSampleItemUseCase {

    SampleItem create(SampleItemData data);
}
