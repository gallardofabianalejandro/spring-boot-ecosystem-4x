# ADR-001: Dead-letter y contador de reintentos: semántica real del broker, no simetría entre starters

**Estado:** ACCEPTED
**Fecha:** 2026-09-13
**Autores:** Usuario + Claude Code
**Contexto:** `pubsub-spring-boot-starter` y `kafka-spring-boot-starter` (monorepo `spring-boot-ecosystem-4x`) — aplica a cualquier starter de mensajería futuro que se agregue al ecosistema.

## Contexto y problema

Se emparejó `pubsub-spring-boot-starter` con `kafka-spring-boot-starter` para que ambos starters de
mensajería tuvieran el mismo nivel de auto-configuración: dead-letter e idempotencia expuestos como
bean, en vez de que un starter tuviera la feature y el otro no.

El impulso natural al emparejar dos starters es portar la feature del más maduro (Kafka) tal cual al
más nuevo (Pub/Sub) "por simetría" — mismo bean, misma forma de configurarlo, mismo README. Ese impulso
es el problema: dead-letter no es un concepto único entre brokers, y copiar el patrón sin verificar qué
parte depende de una capacidad real del broker de origen produce autoconfiguración falsa — un bean que
aparenta resolver algo que en realidad no puede resolver desde el arranque de la app.

Concretamente:

- **Kafka no tiene dead-letter nativo de broker.** `DeadLetterPublishingRecoverer` de `spring-kafka` es
  100% app-side: republica el mensaje desde el cliente a otro tópico después de agotar los reintentos
  configurados en la app. No hay nada que administrar en el broker.
- **Pub/Sub sí tiene dead-letter nativo de broker** (`deadLetterPolicy` en la subscription, con
  `deadLetterTopic` y `maxDeliveryAttempts`) — pero administrarlo desde un bean de arranque de la
  aplicación tiene tres problemas reales, no solo de estilo:
  1. `PubSubAdmin` de Spring Cloud GCP 8.1.1 solo expone `createSubscription(...)`, no
     `updateSubscription(...)`. Un starter que solo puede aplicar la política la primera vez que se crea
     la subscription — y nunca sobre una ya existente — es peor que no ofrecer la feature: dinosaurio a
     medias, tan sorpresivo como no hacer nada, con la diferencia de que aparenta funcionar.
  2. Aplicar `deadLetterPolicy` exige otorgarle a la Service Account de runtime permisos de
     administración de IAM (`roles/pubsub.publisher` en el tópico de descarte y
     `roles/pubsub.subscriber` en la subscription de descarte) que una SA de runtime no debería tener.
  3. Crear infraestructura en el arranque de la app rompe el flujo de `terraform plan`/`apply` como
     fuente de verdad de la infraestructura — el estado real del entorno deja de ser reconstruible solo
     desde Terraform.

Un detalle técnico agrava el punto 1: `Subscriber.getDeliveryAttempt(msg)` solo devuelve un contador
real si la subscription tiene `deadLetterPolicy` nativo configurado en GCP. Sin esa política, cualquier
`maxDeliveryAttempts` evaluado del lado de la app sobre ese contador es letra muerta — el valor siempre
viene vacío.

## Decisión

**Decidimos:** el starter de cada broker implementa dead-letter según la semántica real de ese broker —
app-side donde el broker no tiene la capacidad nativa (Kafka), y limitado al equivalente app-side más
documentación cuando el broker sí la tiene pero administrarla en runtime exige privilegios de
infraestructura o no es actualizable después de creada (Pub/Sub) — nunca copiando el patrón del starter
anterior por simetría entre APIs de starters.

Para Pub/Sub específicamente: `PubsubDeadLetterPublisher` (sobre `PubSubTemplate`) republica un mensaje
al tópico de descarte por decisión explícita del listener — payload inválido, tenant desconocido,
cualquier caso donde el mensaje nunca va a procesarse bien sin importar cuántas veces lo reintente el
broker. No es un reemplazo del `deadLetterPolicy` nativo, es su complemento: la política nativa aporta
el contador de reintentos (`Subscriber.getDeliveryAttempt`) y el reenvío automático por agotamiento de
reintentos; el publisher aporta el descarte inmediato por regla de negocio. El `deadLetterPolicy` nativo
se declara en Terraform/`gcloud`, fuera del código de la app, con la misma lógica con la que el starter
tampoco crea topics ni subscriptions.

Dos detalles de implementación quedan fijados como parte de esta decisión, no como nota aparte, porque
son la evidencia concreta de que "republicar un mensaje" no es idéntico entre Kafka y Pub/Sub:

- Pub/Sub rechaza atributos cuya clave empieza con `goog` al publicar. El contador de reintentos del
  broker viaja en `googclient_deliveryattempt`, así que republicar sin filtrar esos atributos rompe el
  publish. `PubsubDeadLetterPublisher.copyableAttributes(...)` filtra por prefijo antes de copiar.
- No se propaga la ordering key del mensaje original: el tópico de descarte puede no tener message
  ordering habilitado, y publicar con una ordering key ahí falla.

## Alternativas consideradas

### Opción A: Semántica por broker — app-side donde el broker no la tiene, infra + app-side donde sí ← ELEGIDA
- **Pro:** cada starter documenta y hace exactamente lo que puede sostener desde el código de la app,
  sin fingir una capacidad que no tiene (política aplicable solo en creación, nunca en updates).
- **Pro:** no le otorga a la Service Account de runtime privilegios de administración de IAM que no
  necesita para operar.
- **Contra:** los dos starters de mensajería no exponen la misma superficie de configuración de
  dead-letter — alguien que conoce el starter de Kafka no puede asumir que el de Pub/Sub se comporta
  igual sin leer su README.
- **Por qué elegida:** la alternativa (simetría forzada) produce un bean que aparenta resolver dead-letter
  nativo de broker y en realidad solo lo aplicaría en la primera creación de la subscription — un
  starter que miente sobre su propio alcance es más costoso de detectar en producción que uno que
  documenta la asimetría.

### Opción B: `PubsubDeadLetterPublisher` administra también `deadLetterPolicy` vía `PubSubAdmin` en el arranque ← DESCARTADA
- **Pro:** un solo bean cubriría tanto el descarte app-side como la política nativa, más parecido a
  "un starter, una feature completa".
- **Contra:** `PubSubAdmin` 8.1.1 no expone `updateSubscription(...)` — la política solo se aplicaría al
  crear la subscription por primera vez, nunca sobre una ya existente, dejando el comportamiento
  dependiente del orden de despliegue de forma no documentable.
- **Contra:** requiere otorgar `roles/pubsub.publisher`/`roles/pubsub.subscriber` de administración a la
  SA de runtime, privilegio que esa identidad no necesita para su función normal (publicar/consumir).
- **Contra:** crear infraestructura en el arranque de la app rompe `terraform plan`/`apply` como fuente
  de verdad.
- **Por qué descartada:** los tres contras son estructurales (limitación de la librería cliente,
  seguridad, y reproducibilidad de infraestructura), no de estilo — no hay forma de mitigarlos sin dejar
  de hacerlo en runtime.

### Opción C: No implementar ningún dead-letter app-side en Pub/Sub, delegar todo a Terraform + `deadLetterPolicy` nativo ← DESCARTADA
- **Pro:** starter más simple, cero riesgo de administrar infraestructura desde código.
- **Contra:** deja sin cubrir el caso de descarte por regla de negocio (payload inválido, tenant
  desconocido) — casos donde el mensaje nunca sería procesable sin importar cuántas veces lo reintente
  el broker, y donde esperar a agotar `maxDeliveryAttempts` del broker retrasa innecesariamente la
  visibilidad del problema.
- **Contra:** rompe la paridad funcional real con Kafka (que sí resuelve ese caso vía
  `DeadLetterPublishingRecoverer`), sin necesidad — el equivalente app-side es perfectamente viable en
  Pub/Sub vía `PubSubTemplate`, no depende de ninguna capacidad de administración.
- **Por qué descartada:** confunde "no administrar infraestructura desde la app" (correcto) con "no
  ofrecer ningún mecanismo de descarte app-side" (innecesariamente restrictivo) — son decisiones
  independientes.

## Consecuencias

### Positivas
- Ningún starter de mensajería del ecosistema finge una capacidad de broker que no puede sostener desde
  un bean de arranque — la próxima persona que lea el código o el README no se lleva una sorpresa en
  producción.
- La Service Account de runtime de servicios que usan `pubsub-spring-boot-starter` no necesita
  privilegios de administración de IAM sobre topics/subscriptions de descarte.
- El criterio queda generalizado (ver `Implementación`) para cualquier starter de mensajería que se
  agregue al ecosistema — no hace falta redescubrirlo caso por caso.

### Negativas / trade-offs aceptados
- `pubsub-spring-boot-starter` y `kafka-spring-boot-starter` no comparten una API de dead-letter
  100% idéntica — cada uno documenta su propio alcance en su README. Se acepta porque la alternativa
  (forzar paridad de API) escondería la asimetría real de capacidades en vez de exponerla.
- Configurar `deadLetterPolicy` nativo en Pub/Sub queda como paso manual de Terraform/`gcloud`, separado
  del despliegue de la app — quien agrega una subscription nueva debe acordarse de declarar la política
  ahí, el starter no se lo va a recordar en runtime.
- `maxDeliveryAttempts` vive en dos lugares que hay que mantener alineados manualmente: la property
  `app.infra.pubsub.dead-letter.max-delivery-attempts` (usada por `exhausted(message)` cuando sí hay
  contador nativo) y el `max_delivery_attempts` de Terraform.

### Neutras / a monitorear
- Si `PubSubAdmin` en una versión futura de Spring Cloud GCP agrega `updateSubscription(...)`, vale la
  pena revisar si administrar `deadLetterPolicy` desde un bean opcional (`@ConditionalOnProperty`,
  default apagado) deja de tener el problema estructural de la Opción B — hoy se descarta por la
  limitación de la librería, no por principio.
- El criterio general de este ADR (`Implementación`, punto de "criterio para starters futuros") todavía
  no se probó contra un tercer broker real del ecosistema — queda para revisar cuando se agregue uno
  (ej. RabbitMQ, otro broker gestionado de GCP).

## Implementación

- [x] `PubsubDeadLetterPublisher` (app-side) implementado sobre `PubSubTemplate`, sin administrar
      `deadLetterPolicy` ni IAM.
- [x] `deadLetterPolicy` nativo documentado en el README de `pubsub-spring-boot-starter` como
      configuración de Terraform/`gcloud`, con el snippet HCL de referencia.
- [x] Filtrado de atributos `goog*` y no propagación de ordering key al republicar, cubiertos en
      `PubsubDeadLetterPublisher.copyableAttributes(...)` / `publish(...)`.
- [x] Drift doc↔código corregido: `PubsubAutoConfiguration` ahora tiene
      `@ConditionalOnClass(PubSubTemplate.class)`, consistente con lo que el README y el CHANGELOG
      venían afirmando desde la versión 2.0.0 sin que el código lo tuviera.
- [ ] Criterio general de este ADR (ver `## Referencias` → última entrada) incorporado como checklist
      explícito para cualquier starter de mensajería nuevo, no solo como precedente narrado acá.
- [ ] Notificar al equipo del ecosistema (canal del monorepo) sobre la asimetría intencional entre
      `pubsub-spring-boot-starter` y `kafka-spring-boot-starter`.
- Fecha de revisión: cuando se agregue un tercer broker al ecosistema, o si `PubSubAdmin` expone
  `updateSubscription(...)` en una versión futura de Spring Cloud GCP.

## Criterio general para starters de mensajería futuros

Antes de portar una feature de un starter de mensajería a otro: verificar si esa feature depende de una
capacidad real del broker de origen o es puramente app-side. Si el broker destino resuelve la misma
necesidad nativamente pero administrarla exige privilegios de infraestructura o no es actualizable en
runtime (como `PubSubAdmin` sin `updateSubscription`), la feature va a Terraform/IaC y el starter se
limita a documentarla — exponiendo además el equivalente app-side si tiene sentido de negocio hacerlo
(como el descarte explícito por regla de negocio, independiente de la política nativa del broker).

## Referencias
- `starters/pubsub-spring-boot-starter/src/main/java/com/nacionservicios/emv/pubsub/deadletter/PubsubDeadLetterPublisher.java`
- `starters/pubsub-spring-boot-starter/src/main/java/com/nacionservicios/emv/pubsub/autoconfigure/PubsubAutoConfiguration.java`
- `starters/pubsub-spring-boot-starter/README.md` (sección "Dead-letter")
- `starters/kafka-spring-boot-starter` — `DeadLetterPublishingRecoverer`, referencia de contraste (100%
  app-side, sin capacidad nativa de broker que administrar)
- Memoria: `feedback_pubsub_vs_kafka_deadletter_parity` — criterio original registrado el mismo día que
  este ADR
