package com.dellivery.ndrrescue.ai.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dellivery.ndrrescue.ai.dto.ConversationContext;
import com.dellivery.ndrrescue.ai.dto.ConversationDecision;
import com.dellivery.ndrrescue.ai.enums.CustomerIntent;
import com.dellivery.ndrrescue.ai.enums.ProposedAction;
import com.dellivery.ndrrescue.ai.config.GroqConfig;
import com.dellivery.ndrrescue.conversation.enums.ConversationState;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.web.reactive.function.client.WebClient;
import tools.jackson.databind.ObjectMapper;

class GroqClientTest {

    @Test
    void springSelectsGroqClientWhenConfiguredAsProvider() {
        try (AnnotationConfigApplicationContext context =
                     new AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(
                    new MapPropertySource(
                            "groq-test",
                            Map.of(
                                    "ai.provider", "groq",
                                    "ai.groq.api-key", "local-test-key",
                                    "ai.groq.model", "openai/gpt-oss-20b",
                                    "ai.groq.base-url", "https://api.groq.com/openai/v1"
                            )
                    )
            );
            context.getBeanFactory().registerSingleton("objectMapper", new ObjectMapper());
            context.register(GroqConfig.class, GroqClient.class, MockLlmClient.class);
            context.refresh();

            assertNotNull(context.getBean(WebClient.class));
            assertInstanceOf(GroqClient.class, context.getBean(LlmClient.class));
        }
    }

    @Test
    void sendsStructuredRequestAndParsesDecisionFromLocalEndpoint() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        AtomicReference<String> requestBody = new AtomicReference<>();
        AtomicReference<String> authorization = new AtomicReference<>();
        AtomicInteger requestCount = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/chat/completions", exchange -> {
            if (requestCount.incrementAndGet() == 1) {
                byte[] unavailable = "temporary provider error".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(503, unavailable.length);
                try (var responseBody = exchange.getResponseBody()) {
                    responseBody.write(unavailable);
                }
                return;
            }
            requestBody.set(new String(
                    exchange.getRequestBody().readAllBytes(),
                    StandardCharsets.UTF_8
            ));
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            byte[] response = """
                    {
                      "choices": [{
                        "message": {
                          "content": "{\\"reply\\":\\"Would you like another delivery?\\",\\"intent\\":\\"REQUEST_NEW_SLOT\\",\\"proposedAction\\":\\"REATTEMPT\\",\\"requiresConfirmation\\":true,\\"conversationComplete\\":false,\\"language\\":\\"en\\",\\"confidence\\":0.96}"
                        }
                      }]
                    }
                    """.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            try (var responseBody = exchange.getResponseBody()) {
                responseBody.write(response);
            }
        });
        server.start();

        try {
            GroqClient client = new GroqClient(
                    WebClient.builder()
                            .baseUrl("http://127.0.0.1:" + server.getAddress().getPort())
                            .defaultHeader("Authorization", "Bearer local-test-key")
                            .build(),
                    objectMapper,
                    "openai/gpt-oss-20b",
                    12_000
            );
            ConversationDecision decision = client.generateDecision(
                    new ConversationContext(
                            "CUSTOMER_NOT_REACHABLE",
                            "No answer",
                            1,
                            "COD",
                            "en",
                            ConversationState.AWAITING_CUSTOMER.name(),
                            null,
                            null,
                            List.of(new ConversationContext.ConversationHistoryMessage(
                                    "AI",
                                    "Would you like another delivery?"
                            ))
                    ),
                    "Please deliver tomorrow",
                    "Your previous reply did not use Latin script. Rewrite it in English."
            );

            assertEquals(CustomerIntent.REQUEST_NEW_SLOT, decision.intent());
            assertEquals(ProposedAction.REATTEMPT, decision.proposedAction());
            assertTrue(decision.requiresConfirmation());
            assertEquals("Bearer local-test-key", authorization.get());
            var sentRequest = objectMapper.readTree(requestBody.get());
            assertEquals("openai/gpt-oss-20b", sentRequest.path("model").asString());
            assertEquals("json_object", sentRequest.path("response_format")
                    .path("type")
                    .asString());
            String prompt = sentRequest.path("messages").path(1)
                    .path("content")
                    .asString();
            assertTrue(prompt.contains("NDR reason: CUSTOMER_NOT_REACHABLE"));
            assertTrue(prompt.contains("Courier remark: No answer"));
            assertTrue(prompt.contains("AI: Would you like another delivery?"));
            assertTrue(prompt.contains("Please deliver tomorrow"));
            String systemPrompt = sentRequest.path("messages").path(0)
                    .path("content")
                    .asString();
            assertTrue(systemPrompt.contains(
                    "Preferred customer language: English (Latin script)"
            ));
            assertTrue(systemPrompt.contains("Never use Hinglish or Tanglish"));
            assertTrue(systemPrompt.contains(
                    "Your previous reply did not use Latin script"
            ));
            assertEquals(2, requestCount.get());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void reportsMalformedDecisionJsonAsProviderFailure() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/chat/completions", exchange -> {
            byte[] response = """
                    {"choices":[{"message":{"content":"not-json"}}]}
                    """.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            try (var responseBody = exchange.getResponseBody()) {
                responseBody.write(response);
            }
        });
        server.start();

        try {
            GroqClient client = new GroqClient(
                    WebClient.builder()
                            .baseUrl("http://127.0.0.1:" + server.getAddress().getPort())
                            .build(),
                    objectMapper,
                    "openai/gpt-oss-20b",
                    12_000
            );
            assertThrows(
                    LlmProviderException.class,
                    () -> client.generateDecision(
                            new ConversationContext(
                                    "CUSTOMER_NOT_REACHABLE",
                                    null,
                                    1,
                                    "COD",
                                    "en",
                                    ConversationState.AWAITING_CUSTOMER.name(),
                                    null,
                                    null,
                                    List.of()
                            ),
                            "Please deliver tomorrow"
                    )
            );
        } finally {
            server.stop(0);
        }
    }

    @Test
    void convertsRequestTimeoutToProviderFailure() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/chat/completions", exchange -> {
            try {
                Thread.sleep(500);
                byte[] response = "{}".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, response.length);
                try (var responseBody = exchange.getResponseBody()) {
                    responseBody.write(response);
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            } catch (IOException ignored) {
                // The client has already timed out and closed this connection.
            } finally {
                exchange.close();
            }
        });
        server.start();

        try {
            GroqClient client = new GroqClient(
                    WebClient.builder()
                            .baseUrl("http://127.0.0.1:" + server.getAddress().getPort())
                            .build(),
                    new ObjectMapper(),
                    "openai/gpt-oss-20b",
                    50
            );

            LlmProviderException exception = assertThrows(
                    LlmProviderException.class,
                    () -> client.generateDecision(
                            new ConversationContext(
                                    "CUSTOMER_NOT_REACHABLE",
                                    null,
                                    1,
                                    "COD",
                                    "en",
                                    ConversationState.AWAITING_CUSTOMER.name(),
                                    null,
                                    null,
                                    List.of()
                            ),
                            "Where is my parcel?"
                    )
            );
            assertEquals("Groq request timed out", exception.getMessage());
        } finally {
            server.stop(0);
        }
    }
}
