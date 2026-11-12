package com.nacionservicios.emv.decision.provider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nacionservicios.emv.decision.model.Answer;
import com.nacionservicios.emv.decision.model.Question;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClientResponseException;

/** Servidor HTTP local simulado: ningun test llama a TypeSafe. */
class JevDecisionProviderTest {

    private HttpServer server;
    private final AtomicReference<String> path = new AtomicReference<>();
    private final AtomicReference<String> auth = new AtomicReference<>();
    private final AtomicReference<String> body = new AtomicReference<>();

    private JevDecisionProvider start(int status, String response, long delayMs) throws Exception {
        return start(status, response, delayMs, 5000);
    }

    private JevDecisionProvider start(int status, String response, long delayMs, long timeoutMs) throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", ex -> {
            path.set(ex.getRequestURI().getPath());
            auth.set(ex.getRequestHeaders().getFirst("Authorization"));
            body.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            try {
                Thread.sleep(delayMs);
            } catch (InterruptedException ignored) {
            }
            byte[] out = response.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(status, out.length);
            ex.getResponseBody().write(out);
            ex.close();
        });
        server.start();
        return new JevDecisionProvider(
                "http://127.0.0.1:" + server.getAddress().getPort(), "secret-key", "jev-1.13.0", Duration.ofMillis(timeoutMs));
    }

    @AfterEach
    void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    private static Map<String, Question> questions() {
        var q = new LinkedHashMap<String, Question>();
        q.put("urgent", new Question.Noul("urgente?"));
        q.put("team", new Question.Choice("equipo?", Map.of("billing", "pagos", "support", "otros")));
        q.put("severity", new Question.Score("severidad?", List.of("baja", "media", "alta")));
        return q;
    }

    private static final String OK = """
            {"model":"jev-1.13.0","answers":{
              "urgent":{"type":"noul","noul":0.93},
              "team":{"type":"choice","choice":"billing","confidence":0.88,"probabilities":{"billing":0.88,"support":0.12}},
              "severity":{"type":"score","score":1.7,"confidence":0.8,"probabilities":{"baja":0.0,"media":0.3,"alta":0.7},"legend":{"0":"baja","1":"media","2":"alta"}}
            }}""";

    @Test
    void decide_whenOk_thenTypedAnswersAndCorrectRequest() throws Exception {
        var provider = start(200, OK, 0);

        var result = provider.decide(Map.of("message", "stripe roto"), questions());

        assertThat(result.answers().get("urgent")).isEqualTo(new Answer.Noul(0.93));
        assertThat(result.answers().get("team")).isEqualTo(new Answer.Choice("billing", 0.88, Map.of("billing", 0.88, "support", 0.12)));
        assertThat(((Answer.Score) result.answers().get("severity")).score()).isEqualTo(1.7);
        assertThat(result.model()).isEqualTo("jev-1.13.0");
        assertThat(path.get()).isEqualTo("/v1/systemone");
        assertThat(auth.get()).isEqualTo("Bearer secret-key");
        assertThat(body.get()).contains("\"state\"", "stripe roto", "\"type\":\"noul\"", "\"type\":\"choice\"", "\"type\":\"score\"", "jev-1.13.0");
    }

    @Test
    void decide_whenAnswerTypeMismatch_thenFails() throws Exception {
        var wrong = "{\"model\":\"m\",\"answers\":{\"urgent\":{\"type\":\"choice\",\"choice\":\"x\",\"confidence\":0.5,\"probabilities\":{\"x\":0.5}}}}";
        var provider = start(200, wrong, 0);

        assertThatThrownBy(() -> provider.decide(Map.of(), Map.of("urgent", new Question.Noul("?"))))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void decide_whenMissingAnswer_thenFails() throws Exception {
        var provider = start(200, "{\"model\":\"m\",\"answers\":{}}", 0);

        assertThatThrownBy(() -> provider.decide(Map.of(), Map.of("urgent", new Question.Noul("?"))))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void decide_when429_thenHttpExceptionPropagates() throws Exception {
        var provider = start(429, "{\"error\":\"rate\"}", 0);

        assertThatThrownBy(() -> provider.decide(Map.of(), Map.of("urgent", new Question.Noul("?"))))
                .isInstanceOf(RestClientResponseException.class);
    }

    @Test
    void decide_whenSlowerThanTimeout_thenFails() throws Exception {
        var provider = start(200, OK, 2000, 500);

        assertThatThrownBy(() -> provider.decide(Map.of(), questions())).isInstanceOf(RuntimeException.class);
    }

    @Test
    void isExternal_thenTrue() throws Exception {
        assertThat(start(200, OK, 0).external()).isTrue();
    }
}
