package com.nacionservicios.emv.ai.gateway;

public record AiResponse(String text, int inputTokens, int outputTokens, String model) {}
