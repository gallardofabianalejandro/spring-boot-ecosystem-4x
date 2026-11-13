package ${package}.domain.port.in;

import ${package}.domain.model.SampleItem;
import java.util.UUID;

public interface GetSampleItemUseCase {

    SampleItem getById(UUID id);
}
