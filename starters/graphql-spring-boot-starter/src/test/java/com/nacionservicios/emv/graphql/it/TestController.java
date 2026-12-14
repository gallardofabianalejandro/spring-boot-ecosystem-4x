package com.nacionservicios.emv.graphql.it;

import com.nacionservicios.emv.errorhandling.domain.BusinessException;
import com.nacionservicios.emv.errorhandling.domain.DependencyUnavailableException;
import com.nacionservicios.emv.errorhandling.domain.ValidationException;
import com.nacionservicios.emv.errorhandling.errors.CommonErrorCodes;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

import java.util.Map;

@Controller
class TestController {

    @QueryMapping
    String ping() {
        return "pong";
    }

    @QueryMapping
    String missing() {
        throw BusinessException.customerNotFound("cliente 7");
    }

    @QueryMapping
    String invalid() {
        throw ValidationException.builder().errorCode(CommonErrorCodes.VALIDATION_ERROR).build();
    }

    @QueryMapping
    String unavailable() {
        throw DependencyUnavailableException.of("pagos", null);
    }

    @QueryMapping
    String boom() {
        throw new IllegalStateException("jdbc://interno password=secreto");
    }

    @QueryMapping
    Map<String, Object> node() {
        return Map.of("name", "n0");
    }

    @SchemaMapping(typeName = "Node", field = "child")
    Map<String, Object> child(Map<String, Object> parent) {
        return Map.of("name", "hijo");
    }
}
