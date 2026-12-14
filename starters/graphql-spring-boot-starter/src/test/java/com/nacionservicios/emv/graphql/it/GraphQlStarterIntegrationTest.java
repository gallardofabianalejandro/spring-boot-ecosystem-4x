package com.nacionservicios.emv.graphql.it;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.graphql.test.autoconfigure.tester.AutoConfigureGraphQlTester;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

class GraphQlStarterIntegrationTest {

    private static final String DEEP = "{ node { child { child { child { name } } } } }";

    @Nested
    @SpringBootTest(classes = TestApp.class, properties = {
            "app.infra.graphql.max-depth=3", "app.infra.graphql.max-complexity=200"})
    @AutoConfigureGraphQlTester
    @AutoConfigureMockMvc
    class Default {

        @Autowired
        GraphQlTester tester;
        @Autowired
        MockMvc mvc;

        private MvcResult complete(MvcResult result) throws Exception {
            return result.getRequest().isAsyncStarted() ? mvc.perform(asyncDispatch(result)).andReturn() : result;
        }

        @Test
        void query_whenDomainExceptionThrown_thenExtensionsCode() {
            tester.document("{ missing }").execute().errors().satisfy(errors -> {
                assertThat(errors).hasSize(1);
                assertThat(errors.getFirst().getExtensions()).containsEntry("code", "CUSTOMER_NOT_FOUND");
                assertThat(errors.getFirst().getMessage()).isEqualTo("cliente 7");
            });
        }

        @Test
        void query_whenValidationAndUnavailable_thenContractCodes() {
            tester.document("{ invalid }").execute().errors().expect(e ->
                    "VALIDATION_ERROR".equals(e.getExtensions().get("code")));
            tester.document("{ unavailable }").execute().errors().expect(e ->
                    "DEPENDENCY_UNAVAILABLE".equals(e.getExtensions().get("code")));
        }

        @Test
        void query_whenUnexpectedException_thenInternalWithoutDetail() {
            tester.document("{ boom }").execute().errors().satisfy(errors -> {
                assertThat(errors).hasSize(1);
                assertThat(errors.getFirst().getMessage()).doesNotContain("secreto").doesNotContain("jdbc");
                assertThat(errors.getFirst().getExtensions()).containsEntry("code", "INTERNAL_SERVER_ERROR");
            });
        }

        @Test
        void query_whenWithinDepth_thenOk() {
            tester.document("{ node { child { name } } }").execute().path("node.child.name").entity(String.class)
                    .isEqualTo("hijo");
        }

        @Test
        void query_whenDeeperThanLimit_thenError() {
            tester.document(DEEP).execute().errors().satisfy(errors -> assertThat(errors).isNotEmpty());
        }

        @Test
        void http_whenRequestIdSent_thenEchoedInResponseHeader() throws Exception {
            MvcResult started = mvc.perform(post("/graphql").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"query\":\"{ ping }\"}").header("X-Request-ID", "req-42"))
                    .andReturn();

            MvcResult done = complete(started);

            assertThat(done.getResponse().getHeader("X-Request-ID")).isEqualTo("req-42");
            assertThat(done.getResponse().getContentAsString()).contains("pong");
        }

        @Test
        void http_whenNoRequestId_thenGeneratedInResponseHeader() throws Exception {
            MvcResult started = mvc.perform(post("/graphql").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"query\":\"{ ping }\"}"))
                    .andReturn();

            MvcResult done = complete(started);

            assertThat(done.getResponse().getHeader("X-Request-ID")).isNotBlank();
        }

        @Test
        void query_whenIntrospectionInNonProduction_thenAllowed() {
            tester.document("{ __schema { queryType { name } } }").execute()
                    .path("__schema.queryType.name").entity(String.class).isEqualTo("Query");
        }
    }

    @Nested
    @SpringBootTest(classes = TestApp.class)
    @AutoConfigureGraphQlTester
    @ActiveProfiles("production")
    class Production {

        @Autowired
        GraphQlTester tester;

        @Test
        void query_whenIntrospectionInProduction_thenRejected() {
            tester.document("{ __schema { queryType { name } } }").execute().errors()
                    .satisfy(errors -> assertThat(errors).isNotEmpty());
        }

        @Test
        void query_whenNormalQueryInProduction_thenStillWorks() {
            tester.document("{ ping }").execute().path("ping").entity(String.class).isEqualTo("pong");
        }
    }

    @Nested
    @SpringBootTest(classes = TestApp.class, properties = "app.infra.graphql.introspection-in-production=true")
    @AutoConfigureGraphQlTester
    @ActiveProfiles("production")
    class ProductionOptIn {

        @Autowired
        GraphQlTester tester;

        @Test
        void query_whenOptIn_thenIntrospectionAllowed() {
            tester.document("{ __schema { queryType { name } } }").execute()
                    .path("__schema.queryType.name").entity(String.class).isEqualTo("Query");
        }
    }

    @Nested
    @SpringBootTest(classes = TestApp.class, properties = {"app.infra.graphql.max-depth=50",
            "app.infra.graphql.max-complexity=3"})
    @AutoConfigureGraphQlTester
    class Complexity {

        @Autowired
        GraphQlTester tester;

        @Test
        void query_whenMoreComplexThanLimit_thenError() {
            tester.document("{ node { child { child { name } } } }").execute().errors()
                    .satisfy(errors -> assertThat(errors).isNotEmpty());
        }
    }
}
