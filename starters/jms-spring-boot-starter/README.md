# jms-spring-boot-starter

Autoconfiguracion de mensajeria JMS/AMQP para el ecosistema `spring-boot-ecosystem-4x`.
Dos ramas condicionales independientes: IBM MQ (via JMS) y RabbitMQ (via AMQP), cada una
con su propio helper de idempotencia deterministica.

## Que expone

| Bean | Rama | Condicion | Reemplazable |
|---|---|---|---|
| `IdempotentJmsMessageSupport` | IBM MQ | `com.ibm.mq.jakarta.jms.MQConnectionFactory` en classpath + `app.infra.jms.ibm-mq.enabled=true` | si, `@ConditionalOnMissingBean` |
| `IdempotentRabbitMessageSupport` | RabbitMQ | `RabbitTemplate` en classpath + `app.infra.jms.rabbit.enabled=true` | si, `@ConditionalOnMissingBean` |

## Properties (`app.infra.jms.*`)

| Property | Tipo | Default | Descripcion |
|---|---|---|---|
| `app.infra.jms.enabled` | boolean | `true` | Apaga todo el starter |
| `app.infra.jms.ibm-mq.enabled` | boolean | `false` | Activa la rama IBM MQ (JMS) |
| `app.infra.jms.rabbit.enabled` | boolean | `false` | Activa la rama RabbitMQ (AMQP) |

## Ramas independientes

**IBM MQ (JMS)**: se habilita solo cuando la clase `com.ibm.mq.jakarta.jms.MQConnectionFactory`
esta disponible en el classpath (lo aporta `com.ibm.mq:com.ibm.mq.jakarta.client`). La conexion
(host, puerto, canal, queue manager) se configura con las properties estandar `spring.jms.*`
y las propias de IBM MQ — este starter solo aporta el gate y el helper de idempotencia.

**RabbitMQ (AMQP)**: se habilita cuando `RabbitTemplate` esta disponible (lo aporta
`spring-boot-starter-amqp`). Dead-letter exchange/queue quedan a cargo del consumidor via
`spring.rabbitmq.*` y los args estandar de Rabbit (`x-dead-letter-exchange`) — este starter
solo aporta el gate y el helper de idempotencia.

## Idempotencia

Regla dura del proyecto: nunca hacer ack hasta confirmar el procesamiento completo. El
listener debe consultar el helper antes de procesar y persistir el resultado en una store
de idempotencia.

Ambas ramas (`IdempotentJmsMessageSupport`, `IdempotentRabbitMessageSupport`) aportan
metodos auxiliares para armar claves determinisitas basadas en propiedades del mensaje,
nunca UUID random.

## Uso en un consumidor

```xml
<dependency>
    <groupId>com.nacionservicios.emv</groupId>
    <artifactId>jms-spring-boot-starter</artifactId>
</dependency>
```

(la version la resuelve `platform-bom`).

### Configuracion minima (IBM MQ)

```yaml
app.infra.jms.ibm-mq.enabled: true
spring.jms:
  host: localhost
  port: 1414
  queue-manager: QM1
  channel: DEV.ADMIN.SVRCONN
```

### Configuracion minima (RabbitMQ)

```yaml
app.infra.jms.rabbit.enabled: true
spring.rabbitmq:
  host: localhost
  port: 5672
  username: guest
  password: guest
```

## Outbox hacia RabbitMQ: no perder un mensaje sin ruta

`app.infra.jms.rabbit.outbox.enabled=true` publica el outbox en un exchange (`destination`) con la routing key (`key`).
Un confirm del broker solo dice que lo recibio: un exchange sin binding da ack y descarta el mensaje. Con
`app.infra.jms.rabbit.outbox.wait-for-confirms=true` (default) el sink solo termina bien si hay ack y el mensaje no vuelve
devuelto, y el arranque falla si falta alguna de estas propiedades:

```yaml
spring:
  rabbitmq:
    publisher-confirm-type: correlated
    publisher-returns: true
    template:
      mandatory: true
```

Un mensaje devuelto o rechazado lanza y el relay lo deja pendiente. La entrega sigue siendo at-least-once: el consumidor
debe ser idempotente (ver el Inbox del starter `persistence`).
