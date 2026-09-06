# pubsub-spring-boot-starter

Starter para Google Cloud Pub/Sub con soporte de idempotencia determinística.

## Características

- **Idempotencia determinística**: `IdempotentPubsubAckSupport` usa `IdempotencyKeyGenerator.of(messageId)` del core-starter para generar claves estables basadas en el ID del mensaje.
- **Inerte sin dependencias**: `@ConditionalOnClass(PubSubTemplate.class)` garantiza que el starter no hace nada si `spring-cloud-gcp-starter-pubsub` no está presente.
- **Properties tuneables**: ajusta el `ackDeadline` según tu caso de uso.

## Instalación

```xml
<dependency>
    <groupId>com.nacionservicios.emv</groupId>
    <artifactId>pubsub-spring-boot-starter</artifactId>
</dependency>
<dependency>
    <groupId>com.google.cloud</groupId>
    <artifactId>spring-cloud-gcp-starter-pubsub</artifactId>
</dependency>
```

## Configuración

### Properties (`app.infra.pubsub.*`)

| Property | Tipo | Default | Descripción |
|----------|------|---------|-------------|
| `app.infra.pubsub.enabled` | Boolean | `true` | Activa la auto-configuración |
| `app.infra.pubsub.ack-deadline` | Duration | `PT10S` | Deadline de ACK (aumentar si el procesamiento es lento) |

## Uso — IdempotentPubsubAckSupport

```java
@Service
public class MyPubsubListener {

    private final IdempotencyStore idempotencyStore;

    public MyPubsubListener(IdempotencyStore idempotencyStore) {
        this.idempotencyStore = idempotencyStore;
    }

    @PubsubListener(subscription = "my-subscription")
    public void handleMessage(BasicAcknowledgeablePubsubMessage message) {
        // 1. Extrae el messageId del mensaje
        String messageId = message.getPubsubMessage().getMessageId();

        // 2. Intenta adquirir la clave de idempotencia
        boolean canProcess = IdempotentPubsubAckSupport.tryProcess(messageId, idempotencyStore);
        if (!canProcess) {
            return;  // Ignorar si ya fue procesado
        }

        try {
            // 3. Procesar el mensaje
            procesarMensaje(message);

            // 4. Marcar como completado
            IdempotentPubsubAckSupport.markCompleted(messageId, idempotencyStore);
        } catch (Exception e) {
            log.error("Error procesando mensaje", e);
            // NO hacer markCompleted: el contenedor re-entregará el mensaje
            throw e;
        }
        // El framework de Pub/Sub hace ack automáticamente al retornar sin error
    }

    private void procesarMensaje(BasicAcknowledgeablePubsubMessage message) {
        // Tu lógica de procesamiento aquí
    }
}
```

## Comportamiento de reintentos

1. **Procesamiento exitoso**: el framework de Pub/Sub hace ACK automático. El mensaje no se reentrega.
2. **Error (excepción lanzada)**: el framework **no** hace ACK. El mensaje vuelve a la cola tras el `ackDeadline`.
3. **Idempotencia**: si el mensaje se reentrega y `IdempotentPubsubAckSupport.tryProcess()` retorna `ALREADY_PROCESSED`, el listener lo ignora automáticamente.

NUNCA hagas ack manual hasta completar `markCompleted()`. Si el contenedor tira una excepción antes, el mensaje volverá a la cola para reintentos — ese es el mecanismo de resiliencia.

## Notas

- Esta auto-configuración **no proporciona beans de Pub/Sub**. Spring Cloud GCP ya lo hace (via `spring-cloud-gcp-starter-pubsub`).
- Solo registra las propiedades del platform (`PubsubPlatformProperties`) y valida que `PubSubTemplate` esté disponible en el classpath.
- El helper `IdempotentPubsubAckSupport` es una utilidad (no un bean), puedes usarlo directamente en tus listeners.
