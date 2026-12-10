package pfs.transaction;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.concurrent.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@org.springframework.test.context.ActiveProfiles("legacy-test")
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:deduplication-tests")
class PaymentDeduplicationTests {
    @Autowired WebApplicationContext context;
    @Autowired PaymentRepository repository;
    private MockMvc mvc;
    private final JsonMapper json = JsonMapper.builder().build();

    @BeforeEach
    void reset() {
        repository.deleteAll();
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    private MvcResult send(String eventId, int amount, String merchant, String source) throws Exception {
        var body = json.createObjectNode().put("amount", amount).put("merchant", merchant).put("source", source);
        if (eventId != null) body.put("eventId", eventId);
        return mvc.perform(post("/api/transactions").contentType("application/json")
                .content(json.writeValueAsBytes(body))).andReturn();
    }

    private JsonNode accepted(String eventId, int amount, String merchant, String source) throws Exception {
        var result = send(eventId, amount, merchant, source);
        assertEquals(200, result.getResponse().getStatus());
        return json.readTree(result.getResponse().getContentAsByteArray());
    }

    @Test
    void retryReturnsOriginalIdAndTimestampWithoutAnotherInsert() throws Exception {
        var first = accepted("test-1", 5000, " TEST SHOP ", "APPLE_PAY");
        var retry = accepted("test-1", 5000, "TEST SHOP", "APPLE_PAY");
        assertFalse(first.get("duplicate").asBoolean());
        assertTrue(retry.get("duplicate").asBoolean());
        assertEquals(first.get("id"), retry.get("id"));
        assertEquals(first.get("receivedAt"), retry.get("receivedAt"));
        assertEquals(1, repository.count());
    }

    @Test
    void conflictingAmountOrMerchantReturns409AndPreservesOriginal() throws Exception {
        accepted("test-2", 5000, "TEST SHOP", "APPLE_PAY");
        assertEquals(409, send("test-2", 6000, "TEST SHOP", "APPLE_PAY").getResponse().getStatus());
        assertEquals(409, send("test-2", 5000, "OTHER SHOP", "APPLE_PAY").getResponse().getStatus());
        assertEquals(1, repository.count());
        var original = repository.findBySourceAndEventId(TransactionController.Source.APPLE_PAY, "test-2").orElseThrow();
        assertEquals(0, original.getAmount().compareTo(new BigDecimal("5000")));
        assertEquals("TEST SHOP", original.getMerchant());
    }

    @Test
    void differentSourcesOrIdsRemainSeparatePayments() throws Exception {
        accepted("test-3", 5000, "TEST SHOP", "APPLE_PAY");
        accepted("test-3", 5000, "TEST SHOP", "ANDROID_NOTIFICATION");
        accepted("test-4", 5000, "TEST SHOP", "APPLE_PAY");
        assertEquals(3, repository.count());
    }

    @Test
    void requestsWithoutEventIdKeepLegacyBehavior() throws Exception {
        var first = accepted(null, 5000, "TEST SHOP", "APPLE_PAY");
        var second = accepted(null, 5000, "TEST SHOP", "APPLE_PAY");
        assertNotEquals(first.get("id"), second.get("id"));
        assertFalse(second.get("duplicate").asBoolean());
        assertEquals(2, repository.count());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "test id", "한글", "a/b"})
    void rejectsInvalidEventId(String eventId) throws Exception {
        assertEquals(400, send(eventId, 5000, "TEST SHOP", "APPLE_PAY").getResponse().getStatus());
        assertEquals(0, repository.count());
    }

    @Test
    void eventIdLengthBoundary() throws Exception {
        accepted("a".repeat(128), 5000, "TEST SHOP", "APPLE_PAY");
        assertEquals(400, send("a".repeat(129), 5000, "TEST SHOP", "APPLE_PAY").getResponse().getStatus());
        assertEquals(1, repository.count());
    }

    @Test
    void databaseRejectsDuplicateKeysEvenWithoutReceiver() {
        repository.saveAndFlush(new Payment(new BigDecimal("5000"), "TEST SHOP",
                TransactionController.Source.APPLE_PAY, "constraint-test"));
        assertThrows(DataIntegrityViolationException.class, () -> repository.saveAndFlush(
                new Payment(new BigDecimal("5000"), "TEST SHOP", TransactionController.Source.APPLE_PAY, "constraint-test")));
        assertEquals(1, repository.count());
    }

    @Test
    void simultaneousRetriesCreateOnlyOnePayment() throws Exception {
        int count = 8;
        var executor = Executors.newFixedThreadPool(count);
        var ready = new CountDownLatch(count);
        var start = new CountDownLatch(1);
        try {
            var futures = new ArrayList<Future<JsonNode>>();
            for (int i = 0; i < count; i++) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    assertTrue(start.await(10, TimeUnit.SECONDS));
                    return accepted("concurrent-test", 5000, "TEST SHOP", "APPLE_PAY");
                }));
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            Long id = null;
            int inserted = 0;
            for (var future : futures) {
                var result = future.get(20, TimeUnit.SECONDS);
                long current = result.get("id").asLong();
                if (id == null) id = current;
                assertEquals(id.longValue(), current);
                if (!result.get("duplicate").asBoolean()) inserted++;
            }
            assertEquals(1, inserted);
            assertEquals(1, repository.count());
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
        }
    }
}
