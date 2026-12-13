package com.nacionservicios.emv.testing.openapi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class OpenApiContractTest {

    private static final String WRITTEN = """
            openapi: 3.1.0
            paths:
              /api/v1/orders:
                get: {}
                post: {}
              /actuator/health:
                get: {}
            components:
              schemas:
                Order:
                  properties:
                    id: {}
                    total: {}
            """;

    private static String live(String extraPath, String orderProps) {
        return """
                openapi: 3.1.0
                paths:
                  /api/v1/orders:
                    get: {}
                    post: {}
                  %s
                components:
                  schemas:
                    Order:
                      properties:
                        %s
                """.formatted(extraPath, orderProps);
    }

    private static Path write(Path dir) throws Exception {
        return Files.writeString(dir.resolve("c.yaml"), WRITTEN);
    }

    @Test
    void assertSameOperations_whenSameUnderPrefix_thenReturnsThem(@TempDir Path dir) throws Exception {
        var ops = OpenApiContract.assertSameOperations(write(dir), live("/other: {}", "id: {}\n        total: {}"), "/api/v1");

        assertThat(ops).containsExactly("GET /api/v1/orders", "POST /api/v1/orders");
    }

    @Test
    void assertSameOperations_whenApiExposesAnExtraOperation_thenFailsNamingIt(@TempDir Path dir) throws Exception {
        var live = live("/api/v1/extra:\n    get: {}", "id: {}");

        assertThatThrownBy(() -> OpenApiContract.assertSameOperations(write(dir), live, "/api/v1"))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("GET /api/v1/extra");
    }

    @Test
    void assertSameSchemas_whenPropertiesMatchUnderAnotherName_thenPasses(@TempDir Path dir) throws Exception {
        OpenApiContract.assertSameSchemas(write(dir), live("/x: {}", "id: {}\n        total: {}").replace("Order:", "OrderResponse:"));
    }

    @Test
    void assertSameSchemas_whenTheDifferingSchemaIsIgnored_thenPasses(@TempDir Path dir) throws Exception {
        OpenApiContract.assertSameSchemas(write(dir), live("/x: {}", "id: {}\n        amount: {}"), java.util.Set.of("Order"));
    }

    @Test
    void assertSameSchemas_whenAPropertyDiffers_thenFailsNamingTheSchema(@TempDir Path dir) throws Exception {
        var live = live("/x: {}", "id: {}\n        amount: {}");

        assertThatThrownBy(() -> OpenApiContract.assertSameSchemas(write(dir), live))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("Order");
    }
}
