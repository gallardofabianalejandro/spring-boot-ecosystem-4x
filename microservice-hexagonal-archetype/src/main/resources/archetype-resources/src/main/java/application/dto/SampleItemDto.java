package ${package}.application.dto;

import ${package}.domain.model.SampleItem;
import java.math.BigDecimal;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** DTO de aplicacion como record, mapeable 1:1 con SampleItem por ahora. */
public record SampleItemDto(UUID id, String name, @Nullable String description, int quantity, BigDecimal price) {

    public static SampleItemDto from(SampleItem item) {
        return new SampleItemDto(item.id(), item.name(), item.description(), item.quantity(), item.price());
    }
}
