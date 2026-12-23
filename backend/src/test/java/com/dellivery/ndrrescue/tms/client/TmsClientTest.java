package com.dellivery.ndrrescue.tms.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dellivery.ndrrescue.action.dto.AddressCorrectionRequest;
import com.dellivery.ndrrescue.action.dto.PaymentSwitchRequest;
import com.dellivery.ndrrescue.action.dto.ReattemptRequest;
import com.dellivery.ndrrescue.action.dto.RtoRequest;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.web.reactive.function.client.WebClient;
import tools.jackson.databind.ObjectMapper;

class TmsClientTest {

    @Test
    void ndrIngestionRequestsOpenRecordsWithPagination() throws Exception {
        AtomicReference<String> requestTarget = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/ndr", exchange -> {
            requestTarget.set(exchange.getRequestURI().toString());
            byte[] response = """
                    {"data":[],"page":1,"per_page":50,"total":0,"next_page":null}
                    """.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            try (var output = exchange.getResponseBody()) {
                output.write(response);
            }
        });
        server.start();

        try {
            var page = client(server).getNdrsPage(1, 50);

            assertEquals("/v1/ndr?status=open&page=1&per_page=50", requestTarget.get());
            assertEquals(1, page.page());
            assertEquals(50, page.perPage());
            assertEquals(0, page.total());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void pincodeServiceabilityUsesTheDocumentedReadEndpoint() throws Exception {
        AtomicReference<String> path = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/pincodes/", exchange -> {
            path.set(exchange.getRequestURI().getPath());
            byte[] response = "{\"serviceable\":true}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            try (var output = exchange.getResponseBody()) {
                output.write(response);
            }
        });
        server.start();

        try {
            var response = client(server).getPincodeServiceability("600001");
            assertEquals("/v1/pincodes/600001", path.get());
            assertTrue(response.path("serviceable").booleanValue());
            assertThrows(
                    IllegalArgumentException.class,
                    () -> client(server).getPincodeServiceability("invalid")
            );
        } finally {
            server.stop(0);
        }
    }

    @Test
    void writeMethodsUseDocumentedPathsHeadersAndPayloadFields() throws Exception {
        List<CapturedRequest> requests = new ArrayList<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/shipments/", exchange -> {
            requests.add(new CapturedRequest(
                    exchange.getRequestURI().getPath(),
                    exchange.getRequestHeaders().getFirst(HttpHeaders.AUTHORIZATION),
                    exchange.getRequestHeaders().getFirst("Idempotency-Key"),
                    new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)
            ));
            byte[] response = "{}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            try (var output = exchange.getResponseBody()) {
                output.write(response);
            }
        });
        server.start();

        try {
            TmsClient client = client(server);
            client.postReattempt(
                    "awb-1",
                    new ReattemptRequest("2026-12-24", "morning", "confirmed"),
                    "key-reattempt"
            );
            client.postAddressCorrection(
                    "awb-2",
                    new AddressCorrectionRequest("1 Main St", "Near park", "Chennai", "600001"),
                    "key-address"
            );
            client.postPaymentSwitch(
                    "awb-3",
                    new PaymentSwitchRequest("prepaid"),
                    "key-payment"
            );
            client.postRto("awb-4", new RtoRequest("Customer requested return"), "key-rto");

            assertEquals(4, requests.size());
            assertRequest(requests.get(0), "/v1/shipments/awb-1/reattempt", "key-reattempt");
            assertRequest(requests.get(1), "/v1/shipments/awb-2/address", "key-address");
            assertRequest(requests.get(2), "/v1/shipments/awb-3/payment-mode", "key-payment");
            assertRequest(requests.get(3), "/v1/shipments/awb-4/rto", "key-rto");

            ObjectMapper mapper = new ObjectMapper();
            var reattempt = mapper.readTree(requests.get(0).body());
            assertEquals("2026-12-24", reattempt.path("date").asString());
            assertEquals("morning", reattempt.path("slot").asString());
            assertEquals("confirmed", reattempt.path("note").asString());

            var address = mapper.readTree(requests.get(1).body());
            assertEquals("1 Main St", address.path("line1").asString());
            assertEquals("Near park", address.path("landmark").asString());
            assertEquals("Chennai", address.path("city").asString());
            assertEquals("600001", address.path("pincode").asString());

            assertEquals(
                    "prepaid",
                    mapper.readTree(requests.get(2).body()).path("mode").asString()
            );
            assertEquals(
                    "Customer requested return",
                    mapper.readTree(requests.get(3).body()).path("reason").asString()
            );
        } finally {
            server.stop(0);
        }
    }

    @Test
    void retriesServerErrorsWithTheSameIdempotencyKey() throws Exception {
        AtomicInteger attempts = new AtomicInteger();
        List<String> idempotencyKeys = new ArrayList<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/shipments/awb/reattempt", exchange -> {
            idempotencyKeys.add(exchange.getRequestHeaders().getFirst("Idempotency-Key"));
            if (attempts.incrementAndGet() == 1) {
                byte[] unavailable = "temporary error".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(503, unavailable.length);
                try (var output = exchange.getResponseBody()) {
                    output.write(unavailable);
                }
                return;
            }
            byte[] response = "{}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, response.length);
            try (var output = exchange.getResponseBody()) {
                output.write(response);
            }
        });
        server.start();

        try {
            client(server).postReattempt(
                    "awb",
                    new ReattemptRequest("2026-12-24", "morning", "confirmed"),
                    "stable-key"
            );
            assertEquals(2, attempts.get());
            assertEquals(List.of("stable-key", "stable-key"), idempotencyKeys);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void doesNotRetryWhenTheWriteTransportFails() throws Exception {
        AtomicInteger attempts = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/shipments/awb/reattempt", exchange -> {
            attempts.incrementAndGet();
            exchange.close();
        });
        server.start();

        try {
            assertThrows(
                    RuntimeException.class,
                    () -> client(server).postReattempt(
                            "awb",
                            new ReattemptRequest("2026-12-24", "morning", "confirmed"),
                            "stable-key"
                    )
            );
            assertEquals(1, attempts.get());
        } finally {
            server.stop(0);
        }
    }

    private TmsClient client(HttpServer server) {
        return new TmsClient(
                WebClient.builder()
                        .baseUrl("http://127.0.0.1:" + server.getAddress().getPort())
                        .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer test-key")
                        .build()
        );
    }

    private void assertRequest(
            CapturedRequest request,
            String path,
            String idempotencyKey
    ) {
        assertEquals(path, request.path());
        assertEquals("Bearer test-key", request.authorization());
        assertEquals(idempotencyKey, request.idempotencyKey());
        assertTrue(request.body().startsWith("{"));
    }

    private record CapturedRequest(
            String path,
            String authorization,
            String idempotencyKey,
            String body
    ) {
    }
}
