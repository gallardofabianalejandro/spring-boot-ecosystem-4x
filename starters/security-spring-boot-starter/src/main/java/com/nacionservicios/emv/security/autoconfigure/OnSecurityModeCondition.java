package com.nacionservicios.emv.security.autoconfigure;

import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * Compara contra el enum ya enlazado (no contra el string crudo): "api-key" y "API_KEY" valen lo mismo
 * y un valor inválido hace fallar el arranque en vez de dejar sin ningún mecanismo activo.
 */
class OnSecurityModeCondition implements Condition {

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        var expected = (SecurityProperties.Mode) metadata
                .getAnnotationAttributes(ConditionalOnSecurityMode.class.getName()).get("value");
        var actual = Binder.get(context.getEnvironment())
                .bind("app.infra.security.mode", SecurityProperties.Mode.class)
                .orElse(SecurityProperties.Mode.API_KEY);
        return actual == expected;
    }
}
