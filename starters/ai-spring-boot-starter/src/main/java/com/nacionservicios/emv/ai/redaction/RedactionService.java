package com.nacionservicios.emv.ai.redaction;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Enmascara PAN (validado con Luhn), email, CBU/CVU y CUIT/CUIL antes de enviar texto a un modelo. */
public class RedactionService {

    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    private static final Pattern CBU = Pattern.compile("(?<!\\d)\\d{22}(?!\\d)");
    private static final Pattern CUIT = Pattern.compile("(?<!\\d)(?:20|23|24|27|30|33|34)-?\\d{8}-?\\d(?!\\d)");
    private static final Pattern PAN_CANDIDATE = Pattern.compile("(?<!\\d)\\d(?:[ -]?\\d){12,18}(?!\\d)");

    public String redact(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        String out = EMAIL.matcher(text).replaceAll("[EMAIL]");
        out = CBU.matcher(out).replaceAll("[CBU]");
        out = redactPan(out);
        return CUIT.matcher(out).replaceAll("[CUIT]");
    }

    private static String redactPan(String text) {
        Matcher m = PAN_CANDIDATE.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String digits = m.group().replaceAll("[ -]", "");
            m.appendReplacement(sb, Matcher.quoteReplacement(luhn(digits) ? "[PAN]" : m.group()));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private static boolean luhn(String digits) {
        if (digits.length() < 13 || digits.length() > 19) {
            return false;
        }
        int sum = 0;
        boolean dbl = false;
        for (int i = digits.length() - 1; i >= 0; i--) {
            int d = digits.charAt(i) - '0';
            if (dbl) {
                d *= 2;
                if (d > 9) {
                    d -= 9;
                }
            }
            sum += d;
            dbl = !dbl;
        }
        return sum % 10 == 0;
    }
}
