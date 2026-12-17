package com.nacionservicios.emv.jobs;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record JobView(UUID id, String type, @Nullable String dedupeKey, JobStatus status, int attempts, @Nullable String lastError) {
}
