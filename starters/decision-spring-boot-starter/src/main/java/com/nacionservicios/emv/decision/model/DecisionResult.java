package com.nacionservicios.emv.decision.model;

import java.util.Map;

public record DecisionResult(Map<String, Answer> answers, String provider, String model) {}
