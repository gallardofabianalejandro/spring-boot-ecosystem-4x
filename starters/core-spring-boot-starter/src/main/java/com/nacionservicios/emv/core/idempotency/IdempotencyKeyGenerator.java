package com.nacionservicios.emv.core.idempotency;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Clave de idempotencia determinística sobre los inputs de la operación —
 * nunca UUID random. Regla dura del proyecto (CLAUDE.md, sección
 * "Resiliencia e Idempotencia"): un re-run con los mismos inputs debe producir
 * la misma clave, para que el {@link IdempotencyStore} detecte el duplicado.
 */
public final class IdempotencyKeyGenerator {

    private IdempotencyKeyGenerator() {
    }

    /**
     * Compone los inputs con {@code |} como separador y aplica SHA-256.
     * Ejemplo: {@code of("proc-1", trxDate, jobId)}.
     */
    public static String of(String... inputs) {
        if (inputs == null || inputs.length == 0) {
            throw new IllegalArgumentException("Se requiere al menos un input determinístico");
        }
        String joined = String.join("|", inputs);
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(joined.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible en esta JVM", e);
        }
    }
}
