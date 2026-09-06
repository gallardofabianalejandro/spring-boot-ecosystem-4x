# batch-spring-boot-starter

Starter para Spring Batch con soporte automático de distributed locking (ShedLock).

## Características

- **Distributed Locking**: `ShedLock` previene duplicación de tareas batch entre réplicas.
- **Inerte sin dependencias**: `@ConditionalOnClass(LockProvider.class)` + `@ConditionalOnBean(LockProvider.class)` garantiza que el starter no hace nada sin una implementación real de `LockProvider`.
- **Properties tuneables**: ajusta `defaultLockAtMostFor` para la duración máxima del lock.

## Instalación

```xml
<dependency>
    <groupId>com.nacionservicios.emv</groupId>
    <artifactId>batch-spring-boot-starter</artifactId>
</dependency>
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-batch</artifactId>
</dependency>
<!-- Un LockProvider real es OBLIGATORIO. Opción 1: Redis -->
<dependency>
    <groupId>com.nacionservicios.emv</groupId>
    <artifactId>redis-spring-boot-starter</artifactId>
</dependency>
```

## Configuración

### Properties (`app.infra.batch.*`)

| Property | Tipo | Default | Descripción |
|----------|------|---------|-------------|
| `app.infra.batch.enabled` | Boolean | `true` | Activa la auto-configuración |
| `app.infra.batch.distributed-lock.enabled` | Boolean | `true` | Activa ShedLock |
| `app.infra.batch.distributed-lock.default-lock-at-most-for` | Duration | `PT30M` | Duración máxima del lock (referencia para `@SchedulerLock`) |

## Uso — Tareas Batch con Distributed Locking

```java
@Configuration
public class BatchConfiguration {

    @Bean
    public Job miJob(JobBuilderFactory jobs, Step miStep) {
        return jobs.get("miJob")
                .start(miStep)
                .build();
    }

    @Bean
    public Step miStep(StepBuilderFactory steps) {
        return steps.get("miStep")
                .tasklet((contribution, chunkContext) -> {
                    // Tu lógica de batch
                    procesarDatos();
                    return RepeatStatus.FINISHED;
                })
                .build();
    }
}

@Component
public class BatchScheduler {

    private final JobLauncher jobLauncher;
    private final Job miJob;

    public BatchScheduler(JobLauncher jobLauncher, Job miJob) {
        this.jobLauncher = jobLauncher;
        this.miJob = miJob;
    }

    @Scheduled(cron = "0 0 2 * * ?")  // Diariamente a las 2 AM
    @SchedulerLock(
            name = "miJob",
            lockAtMostFor = "PT30M",  // El lock no dura más de 30 min
            lockAtLeastFor = "PT5M"   // El lock se mantiene al menos 5 min (evita re-runs rápidos)
    )
    public void runMiJob() throws Exception {
        jobLauncher.run(miJob, new JobParameters());
    }
}
```

## Comportamiento

1. **Sin ShedLock**: en 3 réplicas, 3 instancias de `runMiJob()` se ejecutan simultáneamente. Resultado: 3x procesamiento.
2. **Con ShedLock + este starter**: solo 1 réplica adquiere el lock y ejecuta. Las otras esperan o retornan. Resultado: 1x procesamiento.

El `LockProvider` real (ej. Redis) es quien maneja la exclusión mutua. Este starter solo facilita la configuración y validación de que esté presente.

## Requisitos

- **Un `LockProvider` debe estar presente en el contexto**. Las opciones son:
  - `redis-spring-boot-starter` (usa Redis como almacén de locks)
  - `jdbc-shedlock-spring-boot-starter` (usa una tabla SQL para locks)
  - Una configuración manual que defina un `@Bean LockProvider`

Si no hay `LockProvider`, la auto-configuración simplemente no se activa, y `@SchedulerLock` no hace nada (la tarea se ejecuta sin lock).

## Notas

- Esta auto-configuración **no proporciona beans de Batch**. Spring Boot ya lo hace (via `spring-boot-starter-batch`).
- Solo registra las propiedades del platform (`BatchPlatformProperties`) y valida que `LockProvider` esté disponible.
- Cada `@Scheduled` que necesite distributed locking debe anotarse con `@SchedulerLock`. Este starter **no lo hace automáticamente** — debes especificar el lock en cada método.
