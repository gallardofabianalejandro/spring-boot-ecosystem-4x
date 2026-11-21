# GCP BigQuery Spring Boot Starter

Spring Boot starter para Google Cloud BigQuery con clases base abstractas para servicios, repositorios y carga de JSON desde GCS. Simplifica la integración con BigQuery y Cloud Storage.

## Características

- `AbstractBigQueryJobService`: Ejecuta queries y procedures con manejo de errores y estadísticas automáticas.
- `AbstractBigQueryRepository`: Base para repositorios con constructores de queries seguros, validación de campos y métodos de extracción de datos.
- `AbstractGcsJsonLoader`: Carga JSON desde GCS con soporte para async (virtual threads), validación y métodos seguros.
- Modelos reutilizables: `GcsLocation`, `LoadResult`, `SortCriteria`.

## Propiedades

| Propiedad | Tipo | Default | Descripción |
|-----------|------|---------|-------------|
| `app.infra.gcp.bigquery.enabled` | Boolean | `true` | Habilita el starter |
| `app.infra.gcp.bigquery.projectId` | String | - | ID de proyecto GCP |
| `app.infra.gcp.bigquery.dataset` | String | - | Nombre del dataset default |
| `app.infra.gcp.bigquery.configuration.connectTimeout` | Integer | `30000` | Timeout de conexión (ms) |
| `app.infra.gcp.bigquery.configuration.readTimeout` | Integer | `30000` | Timeout de lectura (ms) |

## Configuración

```yaml
app:
  infra:
    gcp:
      bigquery:
        enabled: true
        projectId: my-gcp-project
        dataset: analytics
        configuration:
          connectTimeout: 30000
          readTimeout: 30000
```

## Uso

### Servicio de BigQuery

```java
@Service
public class MyBigQueryService extends AbstractBigQueryJobService {
    public MyBigQueryService(BigQuery bigQuery, ResourceLoader resourceLoader) {
        super(bigQuery, resourceLoader);
    }

    public void executeMyJob() {
        executeBigQueryJob(
            "my-job",
            "classpath:queries/my-query.sql",
            Map.of("@param1", "value1"),
            Map.of("param1", QueryParameterValue.string("value1"))
        );
    }
}
```

### Repositorio de BigQuery

```java
@Service
public class MyRepository extends AbstractBigQueryRepository {
    public MyRepository(BigQuery bigQuery) {
        super(bigQuery, "`project.dataset.my_table`");
    }

    public List<MyEntity> findAll(int page, int size) {
        List<String> conditions = new ArrayList<>();
        Map<String, QueryParameterValue> params = newParameterMap();
        SortCriteria sort = SortCriteria.of("created_at", "desc");

        QueryJobConfiguration config = buildDataQuery(conditions, params, sort, page, size);
        TableResult result = executeQuery(config, "findAll");

        List<MyEntity> entities = new ArrayList<>();
        for (FieldValueList row : result.iterateAll()) {
            entities.add(new MyEntity(
                getStringValue(row, "id"),
                getStringValue(row, "name"),
                getTimestampValue(row, "created_at")
            ));
        }
        return entities;
    }
}
```

### Carga de JSON desde GCS

```java
@Service
public class ConfigLoader extends AbstractGcsJsonLoader {
    // ObjectMapper de Jackson 3 (tools.jackson.databind), el que expone Boot 4 por defecto
    public ConfigLoader(ObjectMapper objectMapper) {
        super(objectMapper);
    }

    public Optional<MyConfig> loadConfig() {
        return loadObjectSafe("my-bucket", "config/config.json", MyConfig.class);
    }

    public void loadAsync() {
        loadObjectAsync("my-bucket", "config/config.json", MyConfig.class)
            .thenAccept(opt -> opt.ifPresent(config -> logger.info("Loaded: {}", config)));
    }
}
```

## Dependencias

- Spring Boot 4.1.1+
- google-cloud-bigquery
- google-cloud-storage (opcional, para GCS)
- core-spring-boot-starter

## Nota

Este starter es inerte si `google-cloud-bigquery` no está en el classpath.
