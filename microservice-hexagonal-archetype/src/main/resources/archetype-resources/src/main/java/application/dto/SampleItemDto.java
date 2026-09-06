package ${package}.application.dto;

import ${package}.domain.model.SampleItem;

/** DTO de aplicación como record, mapeable 1:1 con SampleItem por ahora. */
public record SampleItemDto(String id, String name) {

    public static SampleItemDto from(SampleItem item) {
        return new SampleItemDto(item.id(), item.name());
    }
}
