package com.nacionservicios.emv.core.idempotency.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nacionservicios.emv.core.idempotency.IdempotencyConflictException;
import com.nacionservicios.emv.core.idempotency.IdempotentExecutor;
import com.nacionservicios.emv.core.idempotency.InMemoryIdempotentRequestStore;
import com.nacionservicios.emv.core.idempotency.MissingIdempotencyKeyException;
import com.nacionservicios.emv.core.idempotency.RequestInProgressException;
import java.net.URI;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import tools.jackson.databind.json.JsonMapper;

class IdempotentMvcTest {

    record OrderRequest(String item, int qty) {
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
            return ResponseEntity.status(HttpStatus.CREATED).location(URI.create("/orders/" + order.id()))
                    .header("X-Internal", "no").body(order);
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
            return ResponseEntity.status(HttpStatus.CONFLICT).header("Retry-After", "1").body("REQUEST_IN_PROGRESS");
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
        JsonMapper jsonMapper() {
            return JsonMapper.builder().build();
        }

        @Bean
        IdempotentExecutor executor() {
            return new IdempotentExecutor(new InMemoryIdempotentRequestStore());
        }

        @Bean
        IdempotentAspect idempotentAspect(IdempotentExecutor executor, JsonMapper mapper) {
            return new IdempotentAspect(executor, mapper, "Idempotency-Key");
        }
    }

    private AnnotationConfigWebApplicationContext context;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new org.springframework.mock.web.MockServletContext());
        context.register(Config.class);
        context.refresh();
        OrderController.calls = new AtomicInteger();
        OrderController.entered = new CountDownLatch(1);
        OrderController.release = new CountDownLatch(1);
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @AfterEach
    void tearDown() {
        context.close();
    }

    private org.springframework.test.web.servlet.ResultActions send(String path, String key, String body) throws Exception {
        var request = post(path).contentType(MediaType.APPLICATION_JSON).content(body);
        if (key != null) {
            request.header("Idempotency-Key", key);
        }
        return mvc.perform(request);
    }

    @Test
    void create_whenRetriedWithSameKeyAndBody_thenReplaysWithoutExecuting() throws Exception {
        send("/orders", "k1", "{\"item\":\"a\",\"qty\":1}").andExpect(status().isOk())
                .andExpect(content().string("{\"id\":1,\"item\":\"a\"}"));
        send("/orders", "k1", "{\"item\":\"a\",\"qty\":1}").andExpect(status().isOk())
                .andExpect(content().string("{\"id\":1,\"item\":\"a\"}"));

        assertThat(OrderController.calls).hasValue(1);
    }

    @Test
    void create_whenSameKeyWithAnotherBody_thenUnprocessable() throws Exception {
        send("/orders", "k1", "{\"item\":\"a\",\"qty\":1}").andExpect(status().isOk());
        send("/orders", "k1", "{\"item\":\"b\",\"qty\":1}").andExpect(status().isUnprocessableEntity())
                .andExpect(content().string("IDEMPOTENCY_KEY_REUSED"));

        assertThat(OrderController.calls).hasValue(1);
    }

    @Test
    void create_whenNoHeaderAndRequired_thenBadRequestAndNotExecuted() throws Exception {
        send("/orders", null, "{\"item\":\"a\",\"qty\":1}").andExpect(status().isBadRequest())
                .andExpect(content().string("IDEMPOTENCY_KEY_MISSING"));

        assertThat(OrderController.calls).hasValue(0);
    }

    @Test
    void optional_whenNoHeader_thenExecutesEveryTime() throws Exception {
        send("/optional", null, "{\"item\":\"a\",\"qty\":1}").andExpect(status().isOk());
        send("/optional", null, "{\"item\":\"a\",\"qty\":1}").andExpect(status().isOk());

        assertThat(OrderController.calls).hasValue(2);
    }

    @Test
    void optional_whenHeaderPresent_thenIdempotent() throws Exception {
        send("/optional", "k1", "{\"item\":\"a\",\"qty\":1}").andExpect(status().isOk());
        send("/optional", "k1", "{\"item\":\"a\",\"qty\":1}").andExpect(status().isOk());

        assertThat(OrderController.calls).hasValue(1);
    }

    @Test
    void fail_whenMethodThrows_thenKeyIsReleasedAndRetryExecutes() throws Exception {
        send("/fail", "k1", "{\"item\":\"a\",\"qty\":1}").andExpect(status().isInternalServerError());
        send("/fail", "k1", "{\"item\":\"a\",\"qty\":1}").andExpect(status().isOk())
                .andExpect(content().string("{\"id\":2,\"item\":\"a\"}"));

        assertThat(OrderController.calls).hasValue(2);
    }

    @Test
    void created_whenRetried_thenReplaysStatusBodyAndAllowedHeadersOnly() throws Exception {
        send("/created", "k1", "{\"item\":\"a\",\"qty\":1}").andExpect(status().isCreated());
        send("/created", "k1", "{\"item\":\"a\",\"qty\":1}").andExpect(status().isCreated())
                .andExpect(header().string("Location", "/orders/1"))
                .andExpect(header().doesNotExist("X-Internal"))
                .andExpect(content().string("{\"id\":1,\"item\":\"a\"}"));

        assertThat(OrderController.calls).hasValue(1);
    }

    @Test
    void slow_whenSameKeyWhileRunning_thenSecondGets409AndMethodRunsOnce() throws Exception {
        var pool = Executors.newSingleThreadExecutor();
        try {
            var first = pool.submit(() -> send("/slow", "k1", "{\"item\":\"a\",\"qty\":1}").andReturn());
            assertThat(OrderController.entered.await(10, TimeUnit.SECONDS)).isTrue();

            send("/slow", "k1", "{\"item\":\"a\",\"qty\":1}").andExpect(status().isConflict())
                    .andExpect(header().string("Retry-After", "1"));

            OrderController.release.countDown();
            assertThat(first.get(10, TimeUnit.SECONDS).getResponse().getStatus()).isEqualTo(200);
            assertThat(OrderController.calls).hasValue(1);
        } finally {
            OrderController.release.countDown();
            pool.shutdownNow();
        }
    }
}
