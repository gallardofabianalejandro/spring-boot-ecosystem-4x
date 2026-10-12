package com.nacionservicios.emv.core;

/**
 * Constantes compartidas por todo el ecosistema. Reemplaza los AppConstants
 * duplicados de reconciliation_reporting_svc (report.utils.AppConstants) y
 * TheOneReconcilliator (theonereconcilliator.util.AppConstants).
 */
public final class AppConstants {

    private AppConstants() {
    }

    /** Header HTTP de correlation-id, entrante o generado si no viene. */
    public static final String CORRELATION_ID_HEADER = "X-Request-ID";

    /** Regex de sanitizado del correlation-id entrante antes de loguearlo. */
    public static final String CORRELATION_ID_SANITIZE_REGEX = "[^a-zA-Z0-9\\-_.]";

    public static final class Mdc {
        private Mdc() {
        }

        public static final String CORRELATION_ID = "correlationId";
        public static final String REQUEST_PATH = "path";
        public static final String REQUEST_METHOD = "method";
        public static final String TENANT_ID = "tenantId";

        /** Identidad del mensaje en el broker: messageId de Pub/Sub, topic-partition-offset en Kafka. */
        public static final String MESSAGE_ID = "messageId";

        /** Origen del mensaje: topic de Kafka o subscription de Pub/Sub. */
        public static final String MESSAGING_SOURCE = "messagingSource";

        /** Clave determinística usada contra el IdempotencyStore. */
        public static final String IDEMPOTENCY_KEY = "idempotencyKey";
    }
}
