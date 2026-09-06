package ${package}.api.response;

import ${package}.application.dto.SampleItemDto;

public record SampleItemResponse(String id, String name) {

    public static SampleItemResponse from(SampleItemDto dto) {
        return new SampleItemResponse(dto.id(), dto.name());
    }
}
