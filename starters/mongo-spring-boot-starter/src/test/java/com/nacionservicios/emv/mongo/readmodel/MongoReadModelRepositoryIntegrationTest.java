package com.nacionservicios.emv.mongo.readmodel;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.SimpleMongoClientDatabaseFactory;
import org.springframework.data.mongodb.core.mapping.Document;
import org.testcontainers.mongodb.MongoDBContainer;
import org.testcontainers.utility.DockerImageName;

class MongoReadModelRepositoryIntegrationTest {

    @Document("order_detail_view")
    record OrderView(@Id String id, String status, int items) {
    }

    static final MongoDBContainer MONGO = new MongoDBContainer(DockerImageName.parse("mongo:7"));
    static MongoTemplate template;
    MongoReadModelRepository<OrderView> repo;

    @BeforeAll
    static void start() {
        MONGO.start();
        template = new MongoTemplate(new SimpleMongoClientDatabaseFactory(MONGO.getConnectionString() + "/rm"));
    }

    @AfterAll
    static void stop() {
        MONGO.stop();
    }

    @BeforeEach
    void clean() {
        template.dropCollection(OrderView.class);
        repo = new MongoReadModelRepository<>(template, OrderView.class);
    }

    @Test
    void upsertIfNewer_whenFirstEventAndNewerVersion_thenAppliesBoth() {
        assertThat(repo.upsertIfNewer("o-1", 1, new OrderView("o-1", "PLACED", 2))).isTrue();
        assertThat(repo.upsertIfNewer("o-1", 2, new OrderView("o-1", "PAID", 2))).isTrue();

        assertThat(repo.findById("o-1")).get().extracting(OrderView::status).isEqualTo("PAID");
    }

    @Test
    void upsertIfNewer_whenEventsArriveOutOfOrderOrRepeated_thenKeepsTheNewestAndIgnoresTheRest() {
        repo.upsertIfNewer("o-1", 3, new OrderView("o-1", "SHIPPED", 2));

        assertThat(repo.upsertIfNewer("o-1", 2, new OrderView("o-1", "PAID", 2))).as("viejo").isFalse();
        assertThat(repo.upsertIfNewer("o-1", 3, new OrderView("o-1", "SHIPPED", 2))).as("repetido").isFalse();
        assertThat(repo.findById("o-1")).get().extracting(OrderView::status).isEqualTo("SHIPPED");
    }

    @Test
    void upsertIfNewer_whenManyVersionsRace_thenTheHighestWins() throws Exception {
        try (var pool = Executors.newFixedThreadPool(8)) {
            var tasks = IntStream.rangeClosed(1, 40).<Callable<Boolean>>mapToObj(v ->
                    () -> repo.upsertIfNewer("o-9", v, new OrderView("o-9", "v" + v, v))).toList();
            for (var f : pool.invokeAll(tasks)) {
                f.get();
            }
        }
        assertThat(repo.findById("o-9")).get().extracting(OrderView::items).isEqualTo(40);
    }

    @Test
    void findByIds_whenSomeMissing_thenReturnsOnlyTheExistingOnes() {
        repo.upsertIfNewer("a", 1, new OrderView("a", "X", 1));
        repo.upsertIfNewer("b", 1, new OrderView("b", "X", 1));

        assertThat(repo.findByIds(List.of("a", "b", "zzz"))).extracting(OrderView::id).containsExactlyInAnyOrder("a", "b");
        assertThat(repo.findByIds(List.of())).isEmpty();
    }

    @Test
    void findPage_whenManyDocuments_thenReturnsThePageWithTotals() {
        IntStream.rangeClosed(1, 5).forEach(i -> repo.upsertIfNewer("id" + i, 1, new OrderView("id" + i, "X", i)));

        var page = repo.findPage(1, 2);

        assertThat(page.content()).hasSize(2);
        assertThat(page.totalElements()).isEqualTo(5);
        assertThat(page.totalPages()).isEqualTo(3);
    }

    @Test
    void delete_whenExists_thenRemovesIt() {
        repo.upsertIfNewer("d", 1, new OrderView("d", "X", 1));

        repo.delete("d");

        assertThat(repo.findById("d")).isEmpty();
    }
}
