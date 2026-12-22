# pubsub-spring-boot-starter

Autoconfiguración de Google Cloud Pub/Sub para el ecosistema `spring-boot-ecosystem-4x`.

## Qué expone

| Bean | Condición | Reemplazable |
|---|---|---|
| `IdempotentPubsubAckSupport` | `PubSubTemplate` en classpath (via `spring-cloud-gcp-starter-pubsub`) | sí, `@ConditionalOnMissingBean` |
| `PubsubDeadLetterPublisher` | hay un `PubSubTemplate` en contexto + `app.infra.pubsub.dead-letter.enabled=true` | sí, `@ConditionalOnMissingBean` |

Además expone la clase base `AbstractIdempotentPubsubListener<T>` (no es un bean: la extiende
el listener del servicio), que es la forma recomendada de escribir un consumidor idempotente.

El starter **no** crea el `PubSubTemplate`, ni topics, ni subscriptions: eso es
`spring-cloud-gcp-starter-pubsub` más la infraestructura. Sin esa dependencia en el
classpath el starter es inerte (`@ConditionalOnClass(PubSubTemplate.class)`).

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

(la versión la resuelve `platform-bom`).

## Properties (`app.infra.pubsub.*`)

| Property | Tipo | Default | Descripción |
|---|---|---|---|
| `app.infra.pubsub.enabled` | boolean | `true` | Apaga todo el starter |
| `app.infra.pubsub.ack-deadline` | Duration | `PT10S` | Deadline de ACK (aumentar si el procesamiento es lento) |
| `app.infra.pubsub.dead-letter.enabled` | boolean | `true` | Registra el `PubsubDeadLetterPublisher` |
| `app.infra.pubsub.dead-letter.suffix` | String | `-dlq` | Sufijo del tópico de descarte derivado de la subscription |
| `app.infra.pubsub.dead-letter.max-delivery-attempts` | int | `5` | Entregas toleradas antes de descartar (ver la nota del contador) |
| `app.infra.pubsub.dead-letter.topic` | String | — | Tópico de descarte explícito; si se define, pisa la derivación por sufijo |

## Idempotencia

Regla dura del proyecto: nunca hacer ack hasta confirmar el procesamiento completo.

### Forma recomendada: `AbstractIdempotentPubsubListener<T>` (template method)

La clase base resuelve todo el boilerplate — clave determinística, `tryAcquire`,
deserialización, `markCompleted`, MDC, ack/nack, y `release` + rethrow ante error — y deja
al servicio solo la lógica de negocio. Es la gemela de
`AbstractIdempotentKafkaListener<T>` del starter de Kafka: mismos métodos abstractos,
mismos ganchos, mismo contrato ante error.

Implementa `Consumer<BasicAcknowledgeablePubsubMessage>`, que es exactamente la firma que
espera `PubSubTemplate.subscribe(...)`, así que se suscribe sin adaptador intermedio:

```java
@Component
public class PagoListener extends AbstractIdempotentPubsubListener<PagoEvent> {

    private final RegistrarPagoUseCase useCase;

    public PagoListener(IdempotencyStore store, IdempotentPubsubAckSupport support,
                        PubSubMessageConverter converter, RegistrarPagoUseCase useCase) {
        super(store, support, converter);
        this.useCase = useCase;
    }

    @Override
    protected Class<PagoEvent> payloadType() {
        return PagoEvent.class;
    }

    @Override
    protected void handle(PagoEvent payload, BasicAcknowledgeablePubsubMessage message) {
        useCase.registrar(payload);
    }
}
```

```java
pubSubTemplate.subscribe("pagos-sub", pagoListener);
```

| Miembro | Obligatorio | Default |
|---|---|---|
| `handle(T payload, BasicAcknowledgeablePubsubMessage message)` | sí | — |
| `payloadType()` | sí | — |
| `businessKey(message)` | no | `Optional.empty()` → clave por `messageId` |
| `idempotencyTtl()` | no | `10m` |
| `deserialize(message)` | no | `PubSubMessageConverter` del constructor |
| `onDuplicate(message)` | no | no-op (el ack lo hace igual el template) |
| `onFailure(message, exception)` | no | no-op, se ejecuta antes del nack y del rethrow |

Comportamiento del template:

| Situación | Idempotencia | Ack | Excepción |
|---|---|---|---|
| Primera entrega OK | `tryAcquire` + `markCompleted` | `ack()` | — |
| Duplicado ya completado | no toca el store | `ack()` | — |
| Duplicado en curso | no toca el store | `nack()` (se reentrega) | — |
| `handle` falla | `release(key)` | `nack()` (nunca `ack`) | re-lanza |

MDC poblado durante `handle` con la convención del `core-starter` (`AppConstants.Mdc`):
`messagingSource` (subscription), `messageId`, `idempotencyKey` y `correlationId`. El
`correlationId` sale del atributo `X-Request-ID` si el productor lo propaga; si no, del
`messageId` — determinístico, nunca UUID random. El contexto de MDC previo se restaura al
salir (mismo criterio que `MdcCorrelationIdFilter`).

**Deserialización**: el constructor sin `PubSubMessageConverter` usa
`SimplePubSubMessageConverter`, que solo resuelve `String`, `byte[]` y `ByteString`. Para
POJOs hay que registrar un `JacksonPubSubMessageConverter` como bean e inyectarlo — el
starter no lo registra para no imponerle Jackson a quien consume bytes crudos:

```java
@Bean
PubSubMessageConverter pubSubMessageConverter(ObjectMapper objectMapper) {
    return new JacksonPubSubMessageConverter(objectMapper);
}
```

Para descartar un payload veneno en vez de reintentarlo para siempre, combinar con
`PubsubDeadLetterPublisher` desde `onFailure(...)` (ver la sección de dead-letter).

### Forma manual (también soportada)

Sigue siendo válida para casos donde el template method no aplica: ack fuera de orden,
procesamiento en lote, o control fino de cuándo se adquiere y se libera la clave. Se inyecta
el bean y se usa la API de instancia:

```java
@Service
public class PagoListener {

    private final IdempotencyStore idempotencyStore;
    private final IdempotentPubsubAckSupport support;

    public PagoListener(IdempotencyStore idempotencyStore, IdempotentPubsubAckSupport support) {
        this.idempotencyStore = idempotencyStore;
        this.support = support;
    }

    public void onMessage(BasicAcknowledgeablePubsubMessage message) {
        if (!support.shouldProcess(idempotencyStore, message)) {
            var completado = idempotencyStore.statusOf(support.keyOf(message))
                    .filter(IdempotencyStore.IdempotencyStatus.COMPLETED::equals).isPresent();
            if (!completado) {
                message.nack();
                return;
            }
            message.ack();
            return;
        }
        try {
            procesar(message);
            idempotencyStore.markCompleted(support.keyOf(message));
            message.ack();
        } catch (Exception e) {
            idempotencyStore.release(support.keyOf(message));
            message.nack();
            throw e;
        }
    }
}
```

La API estática sigue disponible sin cambios para el código ya escrito:

```java
if (!IdempotentPubsubAckSupport.tryProcess(messageId, idempotencyStore)) {
    return;
}
// procesar...
IdempotentPubsubAckSupport.markCompleted(messageId, idempotencyStore);
```

La clave se arma con `IdempotencyKeyGenerator.of(messageId)` — determinística, nunca UUID
random, para que una reentrega no reprocese un mensaje ya confirmado. Ojo con el alcance:
el `messageId` protege contra **reentregas del broker**, no contra una **republicación** del
mismo evento de negocio (cada publish genera un `messageId` nuevo). Si el productor puede
republicar, usar `support.shouldProcess(store, claveDeNegocio)` con la clave del dominio.

## Dead-letter

Hay dos mecanismos distintos y complementarios, y el starter cubre solo uno de los dos a
propósito.

### 1. `deadLetterPolicy` nativo de la subscription — infraestructura, no código

Pub/Sub tiene dead-letter en el broker: se declara en la subscription con
`deadLetterTopic` + `maxDeliveryAttempts`, y el servicio mueve el mensaje solo. **El starter
no lo configura**, por las mismas razones por las que no crea topics ni subscriptions:

- `PubSubAdmin` de Spring Cloud GCP solo permite `createSubscription(...)`; no expone
  `updateSubscription`, así que desde el código solo se podría aplicar la política en el
  momento de crear la subscription, nunca sobre una existente.
- Habilitarla exige dos bindings de IAM sobre la service account de Pub/Sub
  (`roles/pubsub.publisher` en el tópico de descarte y `roles/pubsub.subscriber` en la
  subscription). Es privilegio de administración que la SA de runtime del servicio no debe
  tener.
- Crear infraestructura en el arranque de la aplicación rompe la reproducibilidad del
  entorno y no sobrevive a un `terraform plan`.

Se declara en Terraform / `gcloud`:

```hcl
resource "google_pubsub_subscription" "pagos" {
  name  = "pagos-sub"
  topic = google_pubsub_topic.pagos.name

  dead_letter_policy {
    dead_letter_topic     = google_pubsub_topic.pagos_dlq.id
    max_delivery_attempts = 5
  }
}
```

Mantener ese `max_delivery_attempts` alineado con
`app.infra.pubsub.dead-letter.max-delivery-attempts`.

### 2. `PubsubDeadLetterPublisher` — dead-letter del lado de la aplicación

Es el equivalente real del `DeadLetterPublishingRecoverer` de spring-kafka: Kafka tampoco
tiene DLQ de broker, el recoverer republica desde el cliente. Sirve para el descarte por
regla de negocio (payload inválido, tenant desconocido) donde el mensaje nunca va a
procesarse bien por más reintentos que haga el broker:

```java
public void onMessage(BasicAcknowledgeablePubsubMessage message) {
    try {
        procesar(message);
        message.ack();
    } catch (PayloadInvalidoException e) {
        deadLetterPublisher.publish(message, e).join();
        message.ack();
    }
}
```

Con la clase base, el mismo descarte va en `onFailure(...)`. Ojo: el template re-lanza igual
la excepción y hace `nack()`, así que ahí el publish es para dejar traza del veneno, no para
evitar la reentrega — si se quiere cortar el reintento, el `deadLetterPolicy` nativo de la
subscription es el mecanismo correcto:

```java
@Override
protected void onFailure(BasicAcknowledgeablePubsubMessage message, RuntimeException exception) {
    if (deadLetterPublisher.exhausted(message.getPubsubMessage())) {
        deadLetterPublisher.publish(message, exception).join();
    }
}
```

- El tópico destino es `app.infra.pubsub.dead-letter.topic` si está definido, o
  `<subscription><suffix>` (default `pagos-sub` → `pagos-sub-dlq`).
- Copia el payload y los atributos originales, y agrega
  `x-dead-letter-original-source`, `x-dead-letter-original-message-id`,
  `x-dead-letter-delivery-attempt`, `x-dead-letter-exception` y
  `x-dead-letter-exception-message`.
- No copia atributos con prefijo `goog` (Pub/Sub los rechaza al publicar) ni la ordering
  key (el tópico de descarte no tiene por qué tener message ordering habilitado).
- El ack del mensaje original queda en manos del listener, a propósito: el starter nunca
  acka por vos.

### Contador de entregas

`deadLetterPublisher.deliveryAttempt(pubsubMessage)` y `exhausted(pubsubMessage)` leen el
contador del broker (`Subscriber.getDeliveryAttempt`). **Pub/Sub solo publica ese contador
si la subscription tiene `deadLetterPolicy` nativo**; sin política, `deliveryAttempt()`
devuelve `Optional.empty()` y `exhausted()` devuelve `false`. Es decir: los dos mecanismos
se complementan — la política nativa aporta el contador, el publisher aporta el descarte
explícito por regla de negocio.

## Fuera de alcance

- Creación de topics / subscriptions / políticas de dead-letter (infraestructura).
- Test de integración contra el emulador de Pub/Sub: el starter no registra beans de
  transporte propios, así que no hay nada que verificar contra un broker real que no cubra
  ya `ApplicationContextRunner`. Por eso `testcontainer` sigue en `null` en `catalog.json`.
