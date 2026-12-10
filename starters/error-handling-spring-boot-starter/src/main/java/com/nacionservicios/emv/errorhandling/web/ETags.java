package com.nacionservicios.emv.errorhandling.web;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** ETag e If-Match sobre una version numerica (concurrencia optimista). El 412 lo decide cada servicio. */
public final class ETags {

    private ETags() {}

    public static String of(long version) {
        return "\"" + version + "\"";
    }

    /** 428 si falta el header, 400 si no es una version. Acepta la forma debil W/"3". */
    public static long requireVersion(String ifMatch) {
        if (ifMatch == null || ifMatch.isBlank()) {
            throw new ResponseStatusException(HttpStatus.PRECONDITION_REQUIRED, "Falta el header If-Match");
        }
        String value = ifMatch.strip();
        if (value.startsWith("W/")) {
            value = value.substring(2);
        }
        if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
            value = value.substring(1, value.length() - 1);
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El header If-Match no es una version valida", e);
        }
    }
}
