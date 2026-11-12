# SDD-003 — Capabilities de IA: ai, vectorstore, rag (+ ejemplo)

Estado: APROBADO e IMPLEMENTADO (2026-10-13); ver §6 para desvíos y pendientes. Stack: Java 25 / Spring Boot 4.1.x / Maven.
Decisión de arquitectura: `docs/adr/ADR-004-ai-capabilities-spring-ai.md` (decision: ADR-005).

## 1. Objetivo
(Incluye una cuarta capability, `decision`, para modelos de decisión tipada tipo Jev — ver 2.3b.)

Ofrecer IA generativa y búsqueda semántica como capabilities seleccionables del catálogo, con proveedor
parametrizable (default Anthropic), embeddings locales por defecto y seguridad de datos incluida.

## 2. Alcance

### 2.1 `ai-spring-boot-starter` (capability `ai`, requires: core, observability, resilience)
- `ChatClient` auto-configurado; bean `ChatClient.Builder` con system prompt opcional (`app.infra.ai.system-prompt`).
- Properties `app.infra.ai.*`:

| Property | Default | Detalle |
|---|---|---|
| `provider` | `anthropic` | selecciona la auto-configuración activa |
| `model` | (del proveedor) | nombre del modelo, parametrizable |
| `max-tokens` | `1024` | tope por respuesta |
| `temperature` | `0.2` | |
| `timeout` | `30s` | vía starter `resilience` |
| `redaction.enabled` | `true` | enmascara PAN (Luhn) y patrones PII en prompts y logs |

- API key: `spring.ai.anthropic.api-key=${ANTHROPIC_API_KEY}`; el starter falla al arrancar si la property es literal.
- Observabilidad: Timer `ai.chat.duration`, contador `ai.tokens` (input/output), MDC `aiModel`; nunca loguea el prompt completo.
- Resiliencia: retry con backoff solo en 429/5xx, circuit breaker; sin retry en 4xx.
- Puerto en `domain`-friendly: interfaz `AiGateway` propia en el starter, para que `application/` no dependa de Spring AI.

### 2.2 `vectorstore-spring-boot-starter` (capability `vectorstore`, requires: core, persistence)
- `VectorStore` sobre pgvector; índice HNSW, distancia coseno, dimensión según el modelo de embeddings.
- Migración Flyway `V__vector_store.sql` (`CREATE EXTENSION IF NOT EXISTS vector` + tabla).
- Embeddings: default local ONNX (`spring-ai-starter-model-transformers`); `app.infra.vectorstore.embedding.provider=local|remote`.
- Testcontainer: `pgvector/pgvector:pg16`.

### 2.3 `rag-spring-boot-starter` (capability `rag`, requires: ai, vectorstore)
- `IngestionService`: lectura (texto/markdown/PDF) → chunking → embeddings → `VectorStore`.
  Id del chunk = SHA-256(fuente + posición + contenido); reingestar no duplica (regla de idempotencia).
  Estado de ingesta persistido por fuente (hash del documento) antes de avanzar.
- `RagService.ask(question)`: retrieval top-k con umbral de similitud + `QuestionAnswerAdvisor`; si no hay
  contexto sobre el umbral responde "sin información" en vez de inventar.
- Properties `app.infra.rag.*`: `top-k=4`, `similarity-threshold=0.6`, `chunk-size`, `chunk-overlap`.

### 2.3b `decision-spring-boot-starter` (capability `decision`, requires: core, resilience)
- Puerto `DecisionGateway`: `decide(state, questions)` con preguntas cerradas (`Choice`, `Score`, `Probability`)
  y respuesta tipada con confianza; sin texto libre.
- Adaptadores por `app.infra.decision.provider`: `rules` (default, determinístico), `llm` (vía capability `ai`,
  salida estructurada) y `jev` (HTTP `RestClient` hacia TypeSafe; key por entorno; sin SDK Java).
- Properties `app.infra.decision.*`: `provider`, `model-version` (pineada), `timeout=2s`,
  `allowed-fields` (allowlist de campos del estado a enviar), `min-confidence` (bajo el umbral → "indeciso").
- Resiliencia: timeout corto y fallback a `rules`; observabilidad: Timer `decision.duration`, contador por
  respuesta y por "indeciso".
- Regla de uso documentada en el README: salida de `decision` nunca dispara por sí sola una acción de alto impacto.
- Fuente de las cifras de velocidad/costo: https://promptql.io/blog/jev-vs-llm (datos del proveedor, no propios).

#### Referencia del adaptador `jev` (verificada 2026-10-13)
Fuente: video https://www.youtube.com/watch?v=fq_nYo4BnrY (Dan Vega, 2026-09-21) y su repo
https://github.com/danvega/jev-spring-boot-starter (comunitario, `0.1.0-SNAPSHOT`, no publicado en Maven Central).
**El repo no declara licencia → no se copia código; solo se usa como referencia del contrato HTTP.**
- Endpoint: `POST {base-url}/v1/systemone` (default `https://api.typesafe.ai`), `Authorization: Bearer <key>`,
  key en `TYPESAFE_API_KEY`; modelo default `jev-latest`, se puede fijar por request (ej. `jev-1.13.0`).
- Request: `{state, questions: {nombre: {type: noul|choice|score, instructions, criteria}}, model}`.
- Respuesta por pregunta: `noul` → probabilidad de sí; `choice` → label + confidence + probabilities;
  `score` → valor ponderado base 0 + confidence + probabilities + legend. Tipos y nombres deben coincidir con lo
  pedido (el adaptador valida y falla si no).
- Sin retry automático en el cliente de referencia; manejo de 429/529 con `Retry-After` queda a cargo de la
  aplicación (acá: starter `resilience`, sin reintentar POST ante timeout ambiguo salvo que sea idempotente).
- Diseño propio: `JevClient`-equivalente interno sobre `RestClient.Builder.clone()` de Boot (hereda timeouts,
  converters y observación), `@ConditionalOnMissingBean`, sin llamadas HTTP al arrancar, `toString` de
  properties con la key redactada. Properties bajo `app.infra.decision.jev.*`.

### 2.4 Catálogo, archetype y comandos
- `catalog.json`: 3 entradas, `category: "ia"`; `compose` con pgvector para `vectorstore` y `rag`.
- `platform-bom`: versión de Spring AI (importa `spring-ai-bom`) y de sus starters.
- Archetype y `/new-service`: nuevas opciones en la entrevista; `.platform.json` las registra.

### 2.5 Ejemplo (`samples/ai-rag-sample`)
- Servicio mínimo con `ai` + `vectorstore` + `rag`.
- Endpoints: `POST /ingest` (carpeta de markdown local, p. ej. los ADR del propio ecosistema) y `POST /ask`.
- Modo sin costo para probar: perfil `local` con embeddings ONNX y `ChatModel` falso; perfil `anthropic`
  usa la key del entorno.

### 2.6 Fase 0 — pruebas locales fuera del banco
Primero todo se valida en la máquina del usuario, con datos 100% sintéticos y sin ninguna conexión al banco:
1. Spike de compilación (Spring AI 2.0.x + Boot 4.1.1) en un proyecto descartable.
2. `samples/ai-rag-sample` con perfil `local` (ONNX + modelo falso) y perfil `anthropic` (key propia en entorno).
3. `samples/decision-triage-sample` (equivalente al `support-triage` del video): `POST /triage` con 3 preguntas
   (urgente = `noul`, equipo = `choice`, severidad = `score`) sobre tickets de conciliación sintéticos;
   adaptadores `rules` y `llm` sin credenciales, `jev` solo si el usuario consigue su `TYPESAFE_API_KEY`.
4. Comparativa propia de precisión/latencia/costo `rules` vs `llm` vs `jev` sobre ~100 tickets sintéticos,
   para validar o no las cifras del proveedor.
5. Recién con esos resultados se decide si pasa a un ADR de adopción dentro del banco (con seguridad).

### 2.4 Catálogo, archetype y comandos
- Servidor MCP / exponer use cases como tools (fase 2).
- Hospedar o entrenar modelos de decisión propios (Jev es propietario y hosteado).
- Fine-tuning, evaluación automática de respuestas.

## 4. Criterios de aceptación
1. `mvn -B clean install` del reactor en verde con los 3 starters nuevos.
2. Tests (TDD, RED primero): redacción de PAN/PII; fallo de arranque con key literal; retry solo en 429/5xx;
   ingesta idempotente (dos corridas = mismas filas); retrieval bajo umbral → "sin información";
   Testcontainers pgvector real. Ningún test llama a un proveedor real.
3. Cambiar `app.infra.ai.provider` y el starter del proveedor funciona sin tocar código del servicio de ejemplo.
4. El sample arranca, ingesta y responde `/ask` en perfil `local` sin credenciales.
5. `decision`: con `provider=rules` y `llm` (modelo falso) pasan los tests; el adaptador `jev` se prueba contra
   un servidor HTTP simulado (WireMock/MockWebServer); campos fuera de `allowed-fields` nunca salen; bajo
   `min-confidence` devuelve "indeciso"; timeout cae a `rules`.
6. `catalog.json` valida (`requires`/`conflictsWith`) y el archetype genera un proyecto que compila con `ai,vectorstore,rag`.

## 5. Riesgos
| Riesgo | Mitigación |
|---|---|
| Spring AI 2.0 sin release GA o incompatibilidad con Boot 4.1.1 | verificar por compilación real antes de implementar; fijar versión en el BOM |
| Costo por tokens | tope `max-tokens`, métrica `ai.tokens`, tests sin proveedor real |
| Fuga de datos sensibles | redacción por defecto, key solo por entorno/Secret Manager, no loguear prompts |
| Dimensión de embeddings distinta al cambiar de modelo | la dimensión se deriva del `EmbeddingModel`; cambiarla exige reindexar (documentado) |

## 6. Estado de implementación (2026-10-13) y desvíos respecto al borrador

Implementados y verificados: `ai` (28 tests), `vectorstore` (13, incluye pgvector real), `rag` (22, incluye pgvector real),
`decision` (36, incluye servidor HTTP simulado para `jev`), `catalog.json` (4 entradas, categoría `ia`), archetype
(pom, compose con `pgvector/pgvector:pg16`, Testcontainers, application.yml) y `samples/ai-rag-sample` (22 tests,
flujo completo `OfflineFlowTest` con pgvector y ONNX reales).

Desvíos deliberados:
- `ai`: no hay property `timeout`; el timeout HTTP se configura con `spring.http.clients.read-timeout` (el retry y el
  circuit breaker son propios). El proveedor se elige por el starter de Spring AI presente; `app.infra.ai.provider` es
  solo el tag de métricas.
- `vectorstore`: sin `embedding.provider=local|remote`; los embeddings los decide el starter de Spring AI en el classpath
  (ONNX es opcional). El esquema es un script Flyway **repetible** (`R__`), sin colisiones de versión con el servicio.
- `rag`: consulta propia (`RagService`) en vez de `QuestionAnswerAdvisor`, para poder garantizar y testear que sin
  contexto sobre el umbral no se llama al modelo. Solo texto y markdown (PDF queda fuera).
- `decision` requiere `ai` (usa `RedactionService` y `AiGateway`), no solo `resilience`. `vectorstore` requiere `persistence`.
- Un único sample (`ai-rag-sample`) cubre RAG y triage; no hay `decision-triage-sample` aparte.
- **Hallazgo:** con `hikari.auto-commit=false` (default del ecosistema) un `JdbcTemplate` fuera de una transacción no
  persiste. El estado de ingesta y las escrituras al vector store ahora van dentro de `TransactionOperations`; lo detectó
  `OfflineFlowTest` (la segunda ingesta reingestaba todo).

Pendiente: probar `ai` contra Anthropic real (requiere `ANTHROPIC_API_KEY` del usuario), probar `jev` contra la API real
(requiere `TYPESAFE_API_KEY`) y la comparativa `rules` vs `llm` vs `jev` (§2.6 punto 4). ADR-005 sigue PROPOSED.

## 7. Plan de ejecución
1. Aprobar ADR-004 y este SDD.
2. Spike: compilar Spring AI 2.0.x contra Boot 4.1.1 (Anthropic + pgvector + ONNX) y confirmar versiones.
3. Tests RED → implementación por starter (lotes chicos, subagentes haiku, contra `docs/STARTER_CONTRACT.md`).
4. Catálogo + archetype + `/new-service`; sample; verificación propia de cada lote.
