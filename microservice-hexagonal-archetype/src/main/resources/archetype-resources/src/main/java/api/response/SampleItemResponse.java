package ${package}.api.response;

import ${package}.application.dto.SampleItemDto;
import java.math.BigDecimal;
import java.util.UUID;

public record SampleItemResponse(UUID id, String name, String description, int quantity, BigDecimal price) {

    public static SampleItemResponse from(SampleItemDto dto) {
        return new SampleItemResponse(dto.id(), dto.name(), dto.description(), dto.quantity(), dto.price());
    }
}
