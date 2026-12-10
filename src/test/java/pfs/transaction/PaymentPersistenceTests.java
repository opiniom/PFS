package pfs.transaction;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;

@org.springframework.test.context.ActiveProfiles("legacy-test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {"server.address=127.0.0.1", "spring.datasource.url=jdbc:h2:mem:payment-tests",
                "spring.jpa.hibernate.ddl-auto=create-drop"})
class PaymentPersistenceTests {
    @Autowired org.springframework.web.context.WebApplicationContext context;
    @Autowired PaymentRepository repository;
    private org.springframework.test.web.servlet.MockMvc mvc;
    private final JsonMapper json = JsonMapper.builder().build();

    @BeforeEach
    void reset() { repository.deleteAll(); mvc = org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup(context).build(); }

    private record TestResponse(int statusCode, String body) {}

    private TestResponse request(String method, String path, String body) throws Exception {
        var builder = org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .request(org.springframework.http.HttpMethod.valueOf(method), path)
                .contentType("application/json");
        if (body != null) builder.content(body);
        var response = mvc.perform(builder).andReturn().getResponse();
        return new TestResponse(response.getStatus(), response.getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
    }
    private JsonNode create(String merchant) throws Exception {
        var response = request("POST", "/api/transactions",
                "{\"amount\":5000,\"merchant\":\"" + merchant + "\",\"source\":\"APPLE_PAY\"}");
        assertEquals(200, response.statusCode());
        return json.readTree(response.body());
    }

    @Test
    void storesPaymentAndReadsItBack() throws Exception {
        var receipt = create(" 가상 상점 ");
        long id = receipt.get("id").asLong();
        assertTrue(id > 0);
        assertNotNull(receipt.get("receivedAt").asText());
        assertEquals(1, repository.count());
        assertEquals("가상 상점", repository.findById(id).orElseThrow().getMerchant());
        var response = request("GET", "/api/transactions/" + id, null);
        assertEquals(200, response.statusCode());
        var stored = json.readTree(response.body());
        assertEquals(id, stored.get("id").asLong());
        assertEquals(5000, stored.get("amount").asInt());
        assertEquals("가상 상점", stored.get("merchant").asText());
        assertEquals("APPLE_PAY", stored.get("source").asText());
        assertEquals(java.time.Instant.parse(receipt.get("receivedAt").asText()).getEpochSecond(),
                java.time.Instant.parse(stored.get("receivedAt").asText()).getEpochSecond());
    }

    @Test
    void pagesNewestFirstWithStableIds() throws Exception {
        var first = create("FIRST TEST");
        var second = create("SECOND TEST");
        var page = json.readTree(request("GET", "/api/transactions?page=0&size=1", null).body());
        assertEquals(2, page.get("totalElements").asInt());
        assertEquals(2, page.get("totalPages").asInt());
        assertEquals(1, page.get("items").size());
        assertEquals(second.get("id").asLong(), page.get("items").get(0).get("id").asLong());
        var next = json.readTree(request("GET", "/api/transactions?page=1&size=1", null).body());
        assertEquals(first.get("id").asLong(), next.get("items").get(0).get("id").asLong());
    }

    @Test
    void missingIdReturns404AndEmptyPageIsValid() throws Exception {
        assertEquals(404, request("GET", "/api/transactions/9223372036854775807", null).statusCode());
        var response = request("GET", "/api/transactions", null);
        assertEquals(200, response.statusCode());
        assertEquals(0, json.readTree(response.body()).get("items").size());
    }

    @Test
    void rejectedPaymentDoesNotWriteToDatabase() throws Exception {
        assertEquals(400, request("POST", "/api/transactions",
                "{\"amount\":-5,\"merchant\":\"TEST\",\"source\":\"APPLE_PAY\"}").statusCode());
        assertEquals(0, repository.count());
    }

    @ParameterizedTest
    @ValueSource(strings = {"page=-1", "size=0", "size=101", "page=abc"})
    void rejectsInvalidPagination(String query) throws Exception {
        assertEquals(400, request("GET", "/api/transactions?" + query, null).statusCode());
    }
}
