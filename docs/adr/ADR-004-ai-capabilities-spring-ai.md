# ADR-004: Capacidades de IA (chat, vector store, RAG) sobre Spring AI, proveedor parametrizable con Anthropic por defecto

**Estado:** ACCEPTED (2026-10-13), condicionado al spike de compilación (Decisión 7)
**Fecha:** 2026-10-13
**Autores:** Usuario + Claude Code
**Contexto:** monorepo `spring-boot-ecosystem-4x` (Boot 4.1.1 / Java 25). Hoy el ecosistema no tiene ninguna
capability de IA (verificado: 0 referencias a `spring-ai`, `pgvector` o `embedding` en poms, código, docs y `catalog.json`).

## Contexto y problema

Los servicios del ecosistema necesitan consumir modelos de lenguaje, búsqueda semántica y RAG sin que cada
equipo reimplemente cliente, resiliencia, observabilidad y filtrado de datos sensibles. El catálogo de
capabilities (`catalog.json`) ya resuelve el mismo problema para datos, mensajería e integración.

Restricciones relevantes:
1. El usuario dispone de cuenta Anthropic; el proveedor debe ser **parametrizable** (cualquier modelo), con
   Anthropic como default.
2. **Anthropic no ofrece modelo de embeddings.** El default de embeddings no puede ser el mismo proveedor del chat.
3. Datos del banco: no deben salir a un proveedor externo sin filtro (PAN, PII). Prohibiciones GCP vigentes:
   sin API keys en código/repo, secretos desde Secret Manager.
4. Persistencia relacional estándar es Cloud SQL PostgreSQL 15+, que soporta `pgvector`.

## Decisión

1. Usar **Spring AI** como abstracción (`ChatModel`/`ChatClient`, `EmbeddingModel`, `VectorStore`, advisors).
   Cambiar de proveedor es cambiar starter + properties, no código del servicio.
2. Tres capabilities nuevas, cada una con su starter propio y entrada en `catalog.json`:
   - `ai` → `ai-spring-boot-starter`: `ChatClient` configurado, métricas/trazas, resiliencia, redacción de PII.
   - `vectorstore` → `vectorstore-spring-boot-starter`: `VectorStore` sobre pgvector, esquema por Flyway.
   - `rag` → `rag-spring-boot-starter`: ingesta idempotente + retrieval con advisor.
3. **Proveedor de chat:** default `spring-ai-starter-model-anthropic`; los demás proveedores (OpenAI, Vertex AI
   Gemini, Ollama, etc.) se agregan como dependencia opcional y se eligen con `app.infra.ai.provider`.
   El starter no impone el SDK de un proveedor concreto en el classpath del consumidor.
4. **Embeddings:** default **local ONNX** (`spring-ai-starter-model-transformers`): corre en proceso, sin red,
   sin costo por token y sin enviar texto del banco a terceros. Es también la pieza rápida (milisegundos) frente a
   un LLM. Embeddings remotos (Vertex, OpenAI) quedan como alternativa parametrizable.
5. **Seguridad por defecto:** filtro de redacción de PAN/PII sobre prompts y logs, activo por defecto
   (`app.infra.ai.redaction.enabled=true`); API keys solo por Secret Manager o variable de entorno, nunca en
   `application.yml` versionado. El starter falla al arrancar si detecta una key literal en properties.
6. **Idempotencia (regla del proyecto):** la ingesta RAG usa ids determinísticos (hash del contenido + fuente);
   re-ejecutar la ingesta no duplica documentos.
7. Versión de Spring AI fijada en `platform-bom` (no en cada starter). La línea compatible con Boot 4 es la 2.0.x;
   **debe verificarse por compilación real contra Boot 4.1.1 antes de aceptar este ADR** (mismo criterio de
   gotchas de paquetes que `STARTER_CONTRACT.md`).

## Alternativas consideradas

### Opción A: Spring AI con starters propios por capability ← ELEGIDA
- **Pro:** encaja con el modelo de capabilities y `requires` del catálogo; proveedor intercambiable.
- **Contra:** Spring AI 2.0 es joven; la API puede moverse entre milestones.

### Opción B: SDK de Anthropic directo, sin abstracción
- **Pro:** menos capas, acceso inmediato a features nuevas del proveedor.
- **Contra:** acopla todos los servicios a un proveedor; incumple el requisito de parametrización.

### Opción C: LangChain4j
- **Pro:** madura, muchos conectores.
- **Contra:** no es del ecosistema Spring (auto-configuración, Micrometer, Testcontainers `@ServiceConnection`
  menos integrados); duplica trabajo que Spring AI ya hace nativo.

### Opción D: Vector store dedicado (Vertex AI Vector Search, Pinecone)
- **Pro:** escala mayor.
- **Contra:** servicio extra, costo y datos fuera de Cloud SQL. pgvector alcanza para el volumen esperado;
  `VectorStore` es una interfaz, migrar después no toca el código del servicio.

## Consecuencias

- Nuevas entradas `ai`, `vectorstore`, `rag` en `catalog.json` (categoría `ia`), con
  `requires` y testcontainer `pgvector/pgvector:pg16` para `vectorstore`/`rag`.
- El archetype y `/new-service` ofrecen las capabilities; `compose.yml` incluye pgvector cuando corresponde.
- Los tests del starter `ai` usan un `ChatModel` falso: ningún test llama a un proveedor real ni consume crédito.
- Riesgo: costo por tokens. Mitigación: métrica `ai.tokens` y tope configurable `app.infra.ai.max-tokens`.

## Decisión 8 (movida)

La capability `decision` (modelos de decisión tipada, p. ej. Jev) se separó en **ADR-005** por tener otro
perfil de riesgo (proveedor propietario y hosteado). Este ADR no depende de ella.

## Resultado del spike (2026-10-13) — Decisión 7 verificada

Proyecto descartable: Boot 4.1.1 / Java 25.0.4 + `spring-ai-bom` **2.0.1** (GA) con `starter-model-anthropic`,
`starter-model-transformers` (ONNX) y `starter-vector-store-pgvector`. Compila y un test de contexto real contra
`pgvector/pgvector:pg16` pasa: embeddings locales de 384 dimensiones (all-MiniLM-L6-v2), `VectorStore.add` +
`similaritySearch` devuelve el documento correcto, `ChatClient.Builder` disponible (key de relleno, sin llamar a
Anthropic). Arranque del contexto: ~28 s la primera vez.

Hallazgos que condicionan el diseño:
- El starter ONNX **descarga el modelo y el tokenizer desde GitHub en el primer arranque** y las libs nativas de
  PyTorch desde `publish.djl.ai`. En el banco (sin salida a internet) hay que precargar el modelo y apuntar
  `spring.ai.embedding.transformer.onnx.model-uri` / `tokenizer.uri` a archivos locales o a un repositorio interno.
  El starter `ai`/`vectorstore` debe documentarlo y fallar con mensaje claro si no puede resolver el modelo.
- El starter ONNX arrastra DJL + PyTorch nativo (tamaño y arranque considerables): debe ser dependencia opcional,
  activada solo con `embedding.provider=local`.
- `initialize-schema` de Spring AI crea tabla/índice solo; en nuestro starter se reemplaza por migración Flyway
  (regla del proyecto), con `initialize-schema=false`.

## Pendiente

- Confirmar si el banco habilita Vertex AI como segundo proveedor.
