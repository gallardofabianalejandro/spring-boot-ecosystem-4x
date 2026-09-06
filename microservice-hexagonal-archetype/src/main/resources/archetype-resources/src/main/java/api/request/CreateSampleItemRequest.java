package ${package}.api.request;

import jakarta.validation.constraints.NotBlank;

public record CreateSampleItemRequest(@NotBlank String name) {
}
