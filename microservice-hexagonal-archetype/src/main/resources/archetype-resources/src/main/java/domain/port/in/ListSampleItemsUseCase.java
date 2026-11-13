package ${package}.domain.port.in;

import ${package}.domain.model.Paged;
import ${package}.domain.model.SampleItem;

public interface ListSampleItemsUseCase {

    Paged<SampleItem> list(int page, int size);
}
