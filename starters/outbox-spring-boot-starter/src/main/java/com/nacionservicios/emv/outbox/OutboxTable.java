package com.nacionservicios.emv.outbox;

import java.util.Map;
import java.util.regex.Pattern;

final class OutboxTable {

    private static final Pattern VALID = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)?");

    private OutboxTable() {
    }

    static String validate(String name) {
        if (!VALID.matcher(name).matches()) {
            throw new IllegalArgumentException("Nombre de tabla invalido: " + name);
        }
        return name;
    }

    static String encode(Map<String, String> headers) {
        var sb = new StringBuilder();
        headers.forEach((k, v) -> sb.append(java.net.URLEncoder.encode(k, java.nio.charset.StandardCharsets.UTF_8))
                .append('=').append(java.net.URLEncoder.encode(v, java.nio.charset.StandardCharsets.UTF_8)).append('\n'));
        return sb.toString();
    }

    static Map<String, String> decode(String text) {
        var out = new java.util.LinkedHashMap<String, String>();
        for (String line : text.split("\n")) {
            int i = line.indexOf('=');
            if (i > 0) {
                out.put(java.net.URLDecoder.decode(line.substring(0, i), java.nio.charset.StandardCharsets.UTF_8),
                        java.net.URLDecoder.decode(line.substring(i + 1), java.nio.charset.StandardCharsets.UTF_8));
            }
        }
        return out;
    }
}
