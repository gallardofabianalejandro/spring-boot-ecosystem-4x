package com.nacionservicios.emv.core.idempotency.web;

import com.nacionservicios.emv.core.idempotency.Fingerprint;
import com.nacionservicios.emv.core.idempotency.IdempotentExecutor;
import com.nacionservicios.emv.core.idempotency.MissingIdempotencyKeyException;
import com.nacionservicios.emv.core.idempotency.ResultCodec;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.ResolvableType;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Aplica {@link IdempotentExecutor} a los metodos {@link Idempotent}. La huella sale de metodo, usuario y los
 * argumentos {@code @RequestBody}, {@code @PathVariable} y {@code @RequestParam}; se guarda status, cuerpo y los
 * headers de {@link #REPLAYED_HEADERS}.
 */
@Aspect
public class IdempotentAspect {

    static final List<String> REPLAYED_HEADERS = List.of(HttpHeaders.LOCATION, HttpHeaders.ETAG);

    record Stored(Integer status, Map<String, List<String>> headers, JsonNode body) {
    }

    private final IdempotentExecutor executor;
    private final JsonMapper mapper;
    private final String headerName;

    public IdempotentAspect(IdempotentExecutor executor, JsonMapper mapper, String headerName) {
        this.executor = executor;
        this.mapper = mapper;
        this.headerName = headerName;
    }

    @Around("@annotation(idempotent)")
    public Object around(ProceedingJoinPoint joinPoint, Idempotent idempotent) throws Throwable {
        var attributes = (ServletRequestAttributes) RequestContextHolder.currentRequestAttributes();
        var request = attributes.getRequest();
        var key = request.getHeader(headerName);
        if (key == null || key.isBlank()) {
            if (idempotent.required()) {
                throw new MissingIdempotencyKeyException(headerName);
            }
            return joinPoint.proceed();
        }

        var method = ((MethodSignature) joinPoint.getSignature()).getMethod();
        var principal = request.getUserPrincipal();
        var fingerprint = Fingerprint.of(method.getDeclaringClass().getName(), method.getName(),
                principal == null ? "" : principal.getName(), argumentsJson(method, joinPoint.getArgs()));

        var original = new AtomicReference<Object>();
        IdempotentExecutor.Result<Stored> result;
        try {
            result = executor.execute(key, fingerprint, () -> {
                try {
                    var value = joinPoint.proceed();
                    original.set(value);
                    return capture(value);
                } catch (Throwable e) {
                    throw new ProceedFailure(e);
                }
            }, codec);
        } catch (ProceedFailure e) {
            throw e.getCause();
        }
        return result.replayed() ? rebuild(result.value(), method) : original.get();
    }

    private Stored capture(Object value) {
        if (value instanceof ResponseEntity<?> entity) {
            var headers = new LinkedHashMap<String, List<String>>();
            for (var name : REPLAYED_HEADERS) {
                var values = entity.getHeaders().get(name);
                if (values != null) {
                    headers.put(name, List.copyOf(values));
                }
            }
            return new Stored(entity.getStatusCode().value(), headers, toTree(entity.getBody()));
        }
        return new Stored(null, Map.of(), toTree(value));
    }

    private Object rebuild(Stored stored, Method method) {
        var returnType = ResolvableType.forMethodReturnType(method);
        if (stored.status() == null) {
            return fromTree(stored.body(), returnType);
        }
        var bodyType = returnType.as(ResponseEntity.class).getGeneric(0);
        var builder = ResponseEntity.status(stored.status());
        stored.headers().forEach((name, values) -> builder.header(name, values.toArray(String[]::new)));
        return builder.body(fromTree(stored.body(), bodyType));
    }

    private JsonNode toTree(Object value) {
        return value == null ? null : mapper.valueToTree(value);
    }

    private Object fromTree(JsonNode node, ResolvableType type) {
        if (node == null || node.isNull()) {
            return null;
        }
        JavaType javaType = type.resolve() == null
                ? mapper.constructType(Object.class)
                : mapper.constructType(type.getType());
        return mapper.treeToValue(node, javaType);
    }

    private String argumentsJson(Method method, Object[] args) {
        var relevant = new ArrayList<Object>();
        var parameters = method.getParameters();
        for (int i = 0; i < parameters.length; i++) {
            var parameter = parameters[i];
            if (parameter.isAnnotationPresent(RequestBody.class) || parameter.isAnnotationPresent(PathVariable.class)
                    || parameter.isAnnotationPresent(RequestParam.class)) {
                relevant.add(args[i]);
            }
        }
        return mapper.writeValueAsString(relevant);
    }

    private final ResultCodec<Stored> codec = new ResultCodec<>() {
        @Override
        public String encode(Stored value) {
            return mapper.writeValueAsString(value);
        }

        @Override
        public Stored decode(String text) {
            return mapper.readValue(text, Stored.class);
        }
    };

    private static final class ProceedFailure extends RuntimeException {
        ProceedFailure(Throwable cause) {
            super(cause);
        }
    }
}
