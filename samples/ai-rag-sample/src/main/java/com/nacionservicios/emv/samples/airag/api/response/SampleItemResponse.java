package com.nacionservicios.emv.samples.airag.api.response;

import com.nacionservicios.emv.samples.airag.application.dto.SampleItemDto;

public record SampleItemResponse(String id, String name) {

    public static SampleItemResponse from(SampleItemDto dto) {
        return new SampleItemResponse(dto.id(), dto.name());
    }
}
