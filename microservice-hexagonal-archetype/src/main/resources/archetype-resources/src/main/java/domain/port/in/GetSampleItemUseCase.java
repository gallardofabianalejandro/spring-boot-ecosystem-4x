package ${package}.domain.port.in;

import ${package}.domain.model.SampleItem;

public interface GetSampleItemUseCase {

    SampleItem getById(String id);
}
