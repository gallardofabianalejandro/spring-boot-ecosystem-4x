# ai-rag-sample

Ejemplo de las capabilities de IA del ecosistema (ADR-004 / ADR-005, SDD-003): `ai`, `vectorstore`, `rag` y `decision`.
Generado con el archetype (`-Dcapabilities=core,errors,observability,openapi,persistence,resilience,ai,vectorstore,rag,decision`)
sobre `platform-parent` + `platform-bom` (Spring Boot 4.1 / Java 25).

## Probarlo sin credenciales (perfil `offline`)

Postgres con pgvector + embeddings ONNX locales + un modelo de chat falso. Sin cuenta ni costo. La primera vez se
descarga el modelo ONNX (queda cacheado en `${java.io.tmpdir}/spring-ai-onnx-model`).

```bash
docker compose up -d postgres          # imagen pgvector/pgvector:pg16
SPRING_PROFILES_ACTIVE=local,offline ./mvnw spring-boot:run

curl -X POST localhost:8080/api/v1/knowledge/ingest                     # ingesta los .md de app.sample.docs-dir (default ../../docs/adr)
curl -X POST localhost:8080/api/v1/knowledge/ask -H 'Content-Type: application/json' \
     -d '{"question":"Por que se eligio Spring AI?"}'                   # respuesta + fuentes; sin contexto => answered=false
curl -X POST localhost:8080/api/v1/triage -H 'Content-Type: application/json' \
     -d '{"message":"El webhook de la api esta caido"}'                 # team, urgent, severity (proveedor rules)
```

`OfflineFlowTest` automatiza este recorrido con Testcontainers.

## Probarlo con Anthropic

```bash
export ANTHROPIC_API_KEY=...            # nunca en application.yml: el arranque falla con una key literal
SPRING_PROFILES_ACTIVE=local ./mvnw spring-boot:run
```

Cambiar de proveedor = reemplazar `spring-ai-starter-model-anthropic` por el starter de otro proveedor y sus `spring.ai.*`;
el codigo del servicio no cambia. El modelo falso del perfil `offline` existe solo para pruebas.

## Triage con otros proveedores (`decision`)

Por defecto `app.infra.decision.provider=rules` (sin red). `llm` y `jev` exigen `app.infra.decision.allowed-fields` y,
para `jev`, `app.infra.decision.jev.api-key: ${TYPESAFE_API_KEY}`. Leer ADR-005 y el README del starter antes de enviar
cualquier dato a un proveedor externo.
