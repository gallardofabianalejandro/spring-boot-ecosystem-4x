package com.nacionservicios.emv.persistence.idempotency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nacionservicios.emv.core.idempotency.IdempotencyConflictException;
import com.nacionservicios.emv.core.idempotency.IdempotentExecutor;
import com.nacionservicios.emv.core.idempotency.MissingIdempotencyKeyException;
import com.nacionservicios.emv.core.idempotency.RequestInProgressException;
import com.nacionservicios.emv.core.idempotency.web.Idempotent;
import com.nacionservicios.emv.core.idempotency.web.IdempotentAspect;
import com.zaxxer.hikari.HikariDataSource;
import java.net.URI;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.json.JsonMapper;

@Testcontainers
class IdempotentPostgresMvcIntegrationTest {

    record OrderRequest(String item) {
    }

    record Order(long id, String item) {
    }

    @RestController
    static class OrderController {
        // static: el controlador va proxiado por CGLIB y los campos de instancia del proxy quedan en null
        static AtomicInteger calls = new AtomicInteger();
        static CountDownLatch entered = new CountDownLatch(1);
        static CountDownLatch release = new CountDownLatch(1);

        @PostMapping("/orders")
        @Idempotent
        Order create(@RequestBody OrderRequest request) {
            return new Order(calls.incrementAndGet(), request.item());
        }

        @PostMapping("/created")
        @Idempotent
        ResponseEntity<Order> created(@RequestBody OrderRequest request) {
            var order = new Order(calls.incrementAndGet(), request.item());
            return ResponseEntity.status(HttpStatus.CREATED).location(URI.create("/orders/" + order.id())).body(order);
        }

        @PostMapping("/fail")
        @Idempotent
        Order fail(@RequestBody OrderRequest request) {
            if (calls.incrementAndGet() == 1) {
                throw new IllegalStateException("boom");
            }
            return new Order(calls.get(), request.item());
        }

        @PostMapping("/optional")
        @Idempotent(required = false)
        Order optional(@RequestBody OrderRequest request) {
            return new Order(calls.incrementAndGet(), request.item());
        }

        @PostMapping("/slow")
        @Idempotent
        Order slow(@RequestBody OrderRequest request) throws InterruptedException {
            calls.incrementAndGet();
            entered.countDown();
            release.await(10, TimeUnit.SECONDS);
            return new Order(1, request.item());
        }
    }

    @RestControllerAdvice
    static class Errors {
        @ExceptionHandler(IdempotencyConflictException.class)
        ResponseEntity<String> conflict() {
            return ResponseEntity.unprocessableEntity().body("IDEMPOTENCY_KEY_REUSED");
        }

        @ExceptionHandler(RequestInProgressException.class)
        ResponseEntity<String> inProgress() {
            return ResponseEntity.status(HttpStatus.CONFLICT).body("REQUEST_IN_PROGRESS");
        }

        @ExceptionHandler(MissingIdempotencyKeyException.class)
        ResponseEntity<String> missing() {
            return ResponseEntity.badRequest().body("IDEMPOTENCY_KEY_MISSING");
        }

        @ExceptionHandler(IllegalStateException.class)
        ResponseEntity<String> failure() {
            return ResponseEntity.internalServerError().body("FAILED");
        }
    }

    @Configuration
    @EnableWebMvc
    @EnableAspectJAutoProxy
    static class Config {
        @Bean
        OrderController orderController() {
            return new OrderController();
        }

        @Bean
        Errors errors() {
            return new Errors();
        }

        @Bean
        IdempotentAspect idempotentAspect() {
            var store = new JdbcIdempotentRequestStore(new JdbcTemplate(dataSource));
            return new IdempotentAspect(new IdempotentExecutor(store), JsonMapper.builder().build(), "Idempotency-Key");
        }
    }

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(DockerImageName.parse("postgres:16-alpine"));

    private static HikariDataSource dataSource;
    private AnnotationConfigWebApplicationContext context;
    private MockMvc mvc;

    @BeforeAll
    static void createPoolAndTable() {
        dataSource = new HikariDataSource();
        dataSource.setJdbcUrl(POSTGRES.getJdbcUrl());
        dataSource.setUsername(POSTGRES.getUsername());
        dataSource.setPassword(POSTGRES.getPassword());
        dataSource.setMaximumPoolSize(8);
        new JdbcTemplate(dataSource).execute("CREATE TABLE IF NOT EXISTS idempotent_requests ("
                + "key VARCHAR(255) PRIMARY KEY, fingerprint VARCHAR(64) NOT NULL, result TEXT, expires_at TIMESTAMP NOT NULL)");
    }

    @AfterAll
    static void closePool() {
        dataSource.close();
    }

    @BeforeEach
    void setUp() {
        new JdbcTemplate(dataSource).execute("DELETE FROM idempotent_requests");
        OrderController.calls = new AtomicInteger();
        OrderController.entered = new CountDownLatch(1);
        OrderController.release = new CountDownLatch(1);
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.register(Config.class);
        context.refresh();
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @AfterEach
    void tearDown() {
        context.close();
    }

    private ResultActions send(String path, String key, String item) throws Exception {
        var request = post(path).contentType(MediaType.APPLICATION_JSON).content("{\"item\":\"" + item + "\"}");
        if (key != null) {
            request.header("Idempotency-Key", key);
        }
        return mvc.perform(request);
    }

    @Test
    void create_whenRetriedWithSameKey_thenReplaysStoredResultWithoutExecuting() throws Exception {
        send("/orders", "k1", "a").andExpect(status().isOk()).andExpect(content().string("{\"id\":1,\"item\":\"a\"}"));
        send("/orders", "k1", "a").andExpect(status().isOk()).andExpect(content().string("{\"id\":1,\"item\":\"a\"}"));

        assertThat(OrderController.calls).hasValue(1);
    }

    @Test
    void create_whenSameKeyWithAnotherBody_thenUnprocessable() throws Exception {
        send("/orders", "k1", "a").andExpect(status().isOk());
        send("/orders", "k1", "b").andExpect(status().isUnprocessableEntity());

        assertThat(OrderController.calls).hasValue(1);
    }

    @Test
    void slow_whenTwoRequestsShareKey_thenOneExecutesAndTheOtherGets409() throws Exception {
        var pool = Executors.newSingleThreadExecutor();
        try {
            var first = pool.submit(() -> send("/slow", "k1", "a").andReturn());
            assertThat(OrderController.entered.await(10, TimeUnit.SECONDS)).isTrue();

            send("/slow", "k1", "a").andExpect(status().isConflict());

            OrderController.release.countDown();
            assertThat(first.get(10, TimeUnit.SECONDS).getResponse().getStatus()).isEqualTo(200);
            assertThat(OrderController.calls).hasValue(1);
        } finally {
            OrderController.release.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void fail_whenMethodThrows_thenKeyIsReleased() throws Exception {
        send("/fail", "k1", "a").andExpect(status().isInternalServerError());
        send("/fail", "k1", "a").andExpect(status().isOk()).andExpect(content().string("{\"id\":2,\"item\":\"a\"}"));

        assertThat(OrderController.calls).hasValue(2);
    }

    @Test
    void create_whenNoHeader_thenBadRequest() throws Exception {
        send("/orders", null, "a").andExpect(status().isBadRequest());

        assertThat(OrderController.calls).hasValue(0);
    }

    @Test
    void optional_whenNoHeader_thenExecutesNormally() throws Exception {
        send("/optional", null, "a").andExpect(status().isOk());
        send("/optional", null, "a").andExpect(status().isOk());

        assertThat(OrderController.calls).hasValue(2);
    }

    @Test
    void created_whenRetried_thenReplaysStatusAndLocation() throws Exception {
        send("/created", "k1", "a").andExpect(status().isCreated());
        send("/created", "k1", "a").andExpect(status().isCreated()).andExpect(header().string("Location", "/orders/1"));

        assertThat(OrderController.calls).hasValue(1);
    }
}
