package ${package}.api.graphql;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.graphql.test.autoconfigure.GraphQlTest;
import org.springframework.graphql.test.tester.GraphQlTester;

/** El contrato (.graphqls) carga y se puede consultar: protege contra un esquema roto antes de agregar controllers. */
@GraphQlTest
class GraphQlSchemaTest {

    @Autowired
    private GraphQlTester tester;

    @Test
    void schema_whenLoaded_thenQueryTypeIsExposed() {
        tester.document("{ __schema { queryType { name } } }")
                .execute()
                .path("__schema.queryType.name")
                .entity(String.class)
                .isEqualTo("Query");
    }
}
