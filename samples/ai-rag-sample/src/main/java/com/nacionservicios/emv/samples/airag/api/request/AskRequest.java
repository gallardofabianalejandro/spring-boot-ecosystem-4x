package com.nacionservicios.emv.samples.airag.api.request;

import jakarta.validation.constraints.NotBlank;

public record AskRequest(@NotBlank String question) {}
