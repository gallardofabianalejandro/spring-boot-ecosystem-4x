package ${package};

import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.client.RestTestClient;

/** Punta a punta por HTTP real: servidor en puerto aleatorio, PostgreSQL real y todas las capas, sin mocks. */
@SpringBootTest(webEnvironment = RANDOM_PORT)
@AutoConfigureRestTestClient
@Import(TestcontainersConfig.class)
@ActiveProfiles("test")
@Sql("classpath:/cleanup-sample-item.sql")
class SampleItemApiEndToEndTest {

    private static final String BASE = "/api/v1/sample-items";

    private final RestTestClient client;

    @Autowired
    SampleItemApiEndToEndTest(RestTestClient client) {
        this.client = client;
    }

    private RestTestClient.ResponseSpec create(String name) {
        return client.post()
                .uri(BASE)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("name", name, "description", "desc", "quantity", 3, "price", 12.5))
                .exchange();
    }

    @Test
    void createThenGetThenDelete_whenFullFlow_thenEachStepReflectsTheDatabase() {
        var location = create("teclado")
                .expectStatus().isCreated()
                .expectHeader().exists("Location")
                .expectBody().jsonPath("$.name").isEqualTo("teclado")
                .returnResult().getResponseHeaders().getLocation();

        client.get().uri(location).exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.price").isEqualTo(12.5);

        client.delete().uri(location).exchange().expectStatus().isNoContent();
        client.get().uri(location).exchange().expectStatus().isNotFound();
    }

    @Test
    void create_whenNameAlreadyExists_thenReturns409() {
        create("repetido").expectStatus().isCreated();

        create("repetido").expectStatus().isEqualTo(409);
    }

    @Test
    void list_whenSeveralItems_thenReturnsThemPaged() {
        create("a").expectStatus().isCreated();
        create("b").expectStatus().isCreated();

        client.get().uri(BASE + "?size=1").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.content.length()").isEqualTo(1)
                .jsonPath("$.totalElements").isEqualTo(2);
    }

    @Test
    void create_whenBodyInvalid_thenReturns422() {
        client.post().uri(BASE).contentType(MediaType.APPLICATION_JSON).body(Map.of("name", "")).exchange()
                .expectStatus().isEqualTo(422);
    }
}
