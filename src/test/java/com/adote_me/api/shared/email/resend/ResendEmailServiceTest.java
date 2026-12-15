package com.adote_me.api.shared.email.resend;

import com.adote_me.api.shared.config.FrontendProperties;
import com.adote_me.api.shared.email.EmailMessage;
import com.adote_me.api.shared.email.EmailProperties;
import com.adote_me.api.shared.email.exception.EmailEnvioException;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;
import jakarta.validation.Validation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ResendEmailServiceTest {

    private final EmailMessage message = new EmailMessage("to@example.org", "Olá", "<p>token-marker</p>");
    private final AtomicInteger requests = new AtomicInteger();
    private final CountDownLatch release = new CountDownLatch(1);
    private HttpServer server;
    private HttpComponentsClientHttpRequestFactory factory;
    private ResendEmailService service;
    private ResendEmailService intercepted;
    private volatile String method;
    private volatile String path;
    private volatile String body;
    private volatile Headers headers;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var config = new ResendConfig();
        var properties = new ResendProperties("test-marker", "from@example.org",
                Duration.ofSeconds(2), Duration.ofMillis(500));
        try (var validators = Validation.buildDefaultValidatorFactory()) {
            factory = config.resendRequestFactory(properties, new EmailProperties("https://example.org/logo", ""),
                    new FrontendProperties("https://example.org"), new MockEnvironment(), validators.getValidator());
        }
        var original = config.resendRestClient(properties, factory);
        intercepted = new ResendEmailService(original.mutate().requestInterceptor((request, bytes, execution) -> {
            path = request.getURI().toString();
            return new MockClientHttpResponse(new byte[0], HttpStatus.OK);
        }).build(), properties);
        var client = original.mutate()
                .baseUrl("http://127.0.0.1:" + server.getAddress().getPort()).build();
        service = new ResendEmailService(client, properties);
    }

    @Test
    void shouldTargetResendWithoutNetworkAccess() {
        intercepted.enviar(message);
        assertThat(path).isEqualTo("https://api.resend.com/emails");
    }

    @AfterEach
    void close() throws Exception {
        release.countDown();
        server.stop(0);
        factory.destroy();
    }

    private void respond(int status) {
        server.createContext("/", exchange -> {
            try (exchange) {
                requests.incrementAndGet();
                method = exchange.getRequestMethod();
                path = exchange.getRequestURI().toString();
                headers = exchange.getRequestHeaders();
                body = new String(exchange.getRequestBody().readAllBytes(), UTF_8);
                if (status == -1) {
                    try {
                        release.await(4, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                } else if (status > 0) {
                    exchange.getResponseHeaders().add("Location", "/redirected");
                    exchange.getResponseHeaders().add("Retry-After", "0");
                    byte[] response = "private-response".getBytes(UTF_8);
                    exchange.sendResponseHeaders(status, response.length);
                    exchange.getResponseBody().write(response);
                }
            }
        });
        server.start();
    }

    @ParameterizedTest
    @ValueSource(ints = {200, 202, 299})
    void shouldSendJsonOnce(int status) {
        respond(status);
        service.enviar(message);
        assertThat(requests.get()).isOne();
        assertThat(method).isEqualTo("POST");
        assertThat(path).isEqualTo("/emails");
        assertThat(headers.getFirst("Authorization")).isEqualTo("Bearer test-marker");
        assertThat(headers.getFirst("Content-Type")).startsWith("application/json");
        var mapper = new JsonMapper();
        assertThat(mapper.readTree(body)).isEqualTo(mapper.readTree("""
                {"from":"from@example.org","to":["to@example.org"],"subject":"Olá","html":"<p>token-marker</p>"}
                """));
    }

    @ParameterizedTest
    @ValueSource(ints = {300, 302, 307, 308, 400, 401, 403, 429, 500, 502, 503})
    void shouldRejectWithoutRedirectOrRetry(int status) {
        respond(status);
        assertFailure("RESPOSTA_HTTP " + status);
        assertThat(requests.get()).isOne();
    }

    @Test
    void shouldNotRepeatPostWhenPeerClosesAfterReadingBody() {
        respond(0);
        assertFailure("COMUNICACAO");
        assertThat(body).contains("token-marker");
        assertThat(requests.get()).isOne();
    }

    @Test
    void shouldTimeOutWaitingForResponse() {
        respond(-1);
        long start = System.nanoTime();
        assertFailure("COMUNICACAO");
        assertThat(Duration.ofNanos(System.nanoTime() - start))
                .isBetween(Duration.ofMillis(350), Duration.ofSeconds(3));
        assertThat(requests.get()).isOne();
    }

    @Test
    void shouldWrapRefusedConnection() {
        server.start();
        server.stop(0);
        assertFailure("COMUNICACAO");
    }

    private void assertFailure(String reason) {
        assertThatThrownBy(() -> service.enviar(message))
                .isInstanceOfSatisfying(EmailEnvioException.class, e -> assertThat(e.motivo()).isEqualTo(reason))
                .hasNoCause().hasMessageNotContaining("private-response")
                .hasMessageNotContaining("token-marker").hasMessageNotContaining("test-marker");
    }

    @Test
    void shouldRedactRepresentations() {
        var request = new ResendEmailRequest("from@example.org", List.of(message.to()), message.subject(), message.html());
        assertThat(message.toString() + request).doesNotContain("example.org", "token-marker", "Olá");
    }
}
