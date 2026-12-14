package com.splitwise.api;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.*;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import org.springframework.http.*;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/** End-to-end test against a real PostgreSQL (Testcontainers, needs Docker running). */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class SplitwiseFlowTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired TestRestTemplate rest;

    private ResponseEntity<JsonNode> call(HttpMethod method, String path, String token, Object body, String idemKey) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) h.setBearerAuth(token);
        if (idemKey != null) h.set("Idempotency-Key", idemKey);
        return rest.exchange(path, method, new HttpEntity<>(body, h), JsonNode.class);
    }

    private JsonNode register(String name) {
        Map<String, Object> body = Map.of("name", name, "email", name + "-" + UUID.randomUUID() + "@test.com",
                "password", "password123");
        ResponseEntity<JsonNode> res = call(HttpMethod.POST, "/api/auth/register", null, body, null);
        assertEquals(HttpStatus.CREATED, res.getStatusCode());
        return res.getBody();
    }

    private BigDecimal balanceOf(String token, long groupId, long userId) {
        JsonNode list = call(HttpMethod.GET, "/api/groups/" + groupId + "/balances", token, null, null).getBody();
        for (JsonNode n : list) {
            if (n.get("userId").asLong() == userId) return n.get("balance").decimalValue();
        }
        throw new AssertionError("no balance row for user " + userId);
    }

    @Test
    void fullFlow() {
        JsonNode alice = register("alice"), bob = register("bob"), carol = register("carol"), dave = register("dave");
        String at = alice.get("token").asText(), bt = bob.get("token").asText(), dt = dave.get("token").asText();
        long a = alice.get("userId").asLong(), b = bob.get("userId").asLong(), c = carol.get("userId").asLong();

        // unauthenticated access is rejected
        assertEquals(HttpStatus.UNAUTHORIZED, call(HttpMethod.GET, "/api/groups", null, null, null).getStatusCode());

        // group + members
        long gid = call(HttpMethod.POST, "/api/groups", at, Map.of("name", "Goa Trip"), null).getBody().get("id").asLong();
        for (JsonNode u : List.of(bob, carol)) {
            ResponseEntity<JsonNode> add = call(HttpMethod.POST, "/api/groups/" + gid + "/members", at,
                    Map.of("email", u.get("email").asText()), null);
            assertEquals(HttpStatus.CREATED, add.getStatusCode());
        }

        // non-members cannot see the group; plain members cannot manage it
        assertEquals(HttpStatus.NOT_FOUND, call(HttpMethod.GET, "/api/groups/" + gid, dt, null, null).getStatusCode());
        assertEquals(HttpStatus.FORBIDDEN, call(HttpMethod.POST, "/api/groups/" + gid + "/members", bt,
                Map.of("email", dave.get("email").asText()), null).getStatusCode());

        // plain members cannot delete the group
        assertEquals(
                HttpStatus.FORBIDDEN,
                call(HttpMethod.DELETE, "/api/groups/" + gid, bt, null, null).getStatusCode()
        );

        // Rs.100 split equally among 3, with an Idempotency-Key that is retried
        Map<String, Object> expense = Map.<String, Object>of("description", "Dinner", "amount", new BigDecimal("100.00"),
                "paidBy", a, "splitType", "EQUAL",
                "splits", List.of(Map.of("userId", a), Map.of("userId", b), Map.of("userId", c)));
        long first = call(HttpMethod.POST, "/api/groups/" + gid + "/expenses", at, expense, "key-1").getBody().get("id").asLong();
        long retry = call(HttpMethod.POST, "/api/groups/" + gid + "/expenses", at, expense, "key-1").getBody().get("id").asLong();
        assertEquals(first, retry);
        assertEquals(1, call(HttpMethod.GET, "/api/groups/" + gid + "/expenses", at, null, null)
                .getBody().get("totalElements").asInt());

        // balances: alice paid 100 and owes 33.34 (she gets the leftover paisa)
        assertEquals(0, new BigDecimal("66.66").compareTo(balanceOf(at, gid, a)));
        assertEquals(0, new BigDecimal("-33.33").compareTo(balanceOf(at, gid, b)));
        assertEquals(0, new BigDecimal("-33.33").compareTo(balanceOf(at, gid, c)));

        // invalid split is rejected with 400
        Map<String, Object> bad = Map.<String, Object>of("description", "Taxi", "amount", new BigDecimal("50.00"),
                "paidBy", b, "splitType", "PERCENTAGE",
                "splits", List.of(Map.of("userId", a, "value", 60), Map.of("userId", b, "value", 30)));
        assertEquals(HttpStatus.BAD_REQUEST,
                call(HttpMethod.POST, "/api/groups/" + gid + "/expenses", bt, bad, null).getStatusCode());

        // settlement: bob pays alice back
        Map<String, Object> settle = Map.of("payerId", b, "payeeId", a, "amount", new BigDecimal("33.33"));
        assertEquals(HttpStatus.CREATED,
                call(HttpMethod.POST, "/api/groups/" + gid + "/settlements", bt, settle, null).getStatusCode());
        assertEquals(0, BigDecimal.ZERO.compareTo(balanceOf(at, gid, b)));

        // simplified debts: only carol -> alice remains
        JsonNode transfers = call(HttpMethod.GET, "/api/groups/" + gid + "/balances/simplified", at, null, null).getBody();
        assertEquals(1, transfers.size());
        assertEquals(c, transfers.get(0).get("fromUserId").asLong());
        assertEquals(a, transfers.get(0).get("toUserId").asLong());

        // deleting the expense reverses its balance effect and is audited
        assertEquals(HttpStatus.NO_CONTENT,
                call(HttpMethod.DELETE, "/api/groups/" + gid + "/expenses/" + first, at, null, null).getStatusCode());
        // the settlement stays on record, so alice now owes bob the 33.33 he paid back
        assertEquals(0, new BigDecimal("-33.33").compareTo(balanceOf(at, gid, a)));
        assertEquals(0, new BigDecimal("33.33").compareTo(balanceOf(at, gid, b)));
        assertEquals(0, BigDecimal.ZERO.compareTo(balanceOf(at, gid, c)));
        JsonNode activity = call(HttpMethod.GET, "/api/groups/" + gid + "/activity", at, null, null).getBody();
        assertTrue(activity.get("totalElements").asInt() >= 5);
    }

    
@Test
void concurrentExpenseCreationKeepsBalancesConsistent() throws Exception {

    // 1. Register two users
    JsonNode alice = register("concurrentAlice");
    JsonNode bob = register("concurrentBob");

    String token = alice.get("token").asText();

    long aliceId = alice.get("userId").asLong();
    long bobId = bob.get("userId").asLong();

    // 2. Create a group
    long groupId = call(
            HttpMethod.POST,
            "/api/groups",
            token,
            Map.of("name", "Concurrency Test"),
            null
    ).getBody().get("id").asLong();

    // 3. Add Bob to the group
    ResponseEntity<JsonNode> memberResponse = call(
            HttpMethod.POST,
            "/api/groups/" + groupId + "/members",
            token,
            Map.of("email", bob.get("email").asText()),
            null
    );

    assertEquals(HttpStatus.CREATED, memberResponse.getStatusCode());

    // 4. Configure concurrent requests
    int requestCount = 20;

    ExecutorService executor = Executors.newFixedThreadPool(requestCount);

    CountDownLatch ready = new CountDownLatch(requestCount);
    CountDownLatch start = new CountDownLatch(1);

    try {
        List<Future<ResponseEntity<JsonNode>>> futures = new ArrayList<>();

        for (int i = 0; i < requestCount; i++) {

            final int requestNumber = i;

            futures.add(executor.submit(() -> {

                ready.countDown();

                if (!start.await(15, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Start signal timed out");
                }

                Map<String, Object> expense = Map.of(
                        "description", "Concurrent Expense " + requestNumber,
                        "amount", new BigDecimal("1000.00"),
                        "paidBy", aliceId,
                        "splitType", "EQUAL",
                        "splits", List.of(
                                Map.of("userId", aliceId),
                                Map.of("userId", bobId)
                        )
                );

                return call(
                        HttpMethod.POST,
                        "/api/groups/" + groupId + "/expenses",
                        token,
                        expense,
                        "concurrent-key-" + requestNumber
                );
            }));
        }

        // 5. Wait until all workers are ready
        assertTrue(ready.await(20, TimeUnit.SECONDS));

        // Release all workers together
        start.countDown();

        // 6. Every request must succeed
        for (Future<ResponseEntity<JsonNode>> future : futures) {

            ResponseEntity<JsonNode> response =
                    future.get(90, TimeUnit.SECONDS);

            assertEquals(
                    HttpStatus.CREATED,
                    response.getStatusCode()
            );
        }

    } finally {
        start.countDown();
        executor.shutdownNow();
    }

    // 7. Verify all expenses were persisted
    JsonNode expenses = call(
            HttpMethod.GET,
            "/api/groups/" + groupId + "/expenses",
            token,
            null,
            null
    ).getBody();

    assertEquals(
            requestCount,
            expenses.get("totalElements").asInt()
    );

    // 8. Verify balances
    BigDecimal aliceBalance = balanceOf(token, groupId, aliceId);
    BigDecimal bobBalance = balanceOf(token, groupId, bobId);

    assertEquals(
            0,
            new BigDecimal("10000.00").compareTo(aliceBalance)
    );

    assertEquals(
            0,
            new BigDecimal("-10000.00").compareTo(bobBalance)
    );

    // 9. Verify zero-sum invariant
    assertEquals(
            0,
            BigDecimal.ZERO.compareTo(aliceBalance.add(bobBalance))
    );
}

}

