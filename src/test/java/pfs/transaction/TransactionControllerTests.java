package pfs.transaction;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import static org.junit.jupiter.api.Assertions.*;

@org.springframework.test.context.ActiveProfiles("legacy-test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = "server.address=127.0.0.1")
class TransactionControllerTests {
    @org.springframework.beans.factory.annotation.Autowired
    org.springframework.web.context.WebApplicationContext context;

    private record TestResponse(int statusCode, String body) {}

    private TestResponse post(String body) throws Exception {
        var mvc = org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup(context).build();
        var response = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .post("/api/transactions").contentType("application/json").content(body))
                .andReturn().getResponse();
        return new TestResponse(response.getStatus(), response.getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
    }
    @ParameterizedTest
    @ValueSource(strings = {"APPLE_PAY", "ANDROID_NOTIFICATION"})
    void receivesSyntheticPayment(String source) throws Exception {
        var response = post("{\"amount\":5000,\"merchant\":\" 가상 상점 \",\"source\":\"" + source + "\"}");
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("\"status\":\"RECEIVED\""));
        assertTrue(response.body().contains("\"amount\":5000"));
        assertTrue(response.body().contains("\"merchant\":\"가상 상점\""));
        assertTrue(response.body().contains("\"source\":\"" + source + "\""));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{}", "null", "{", "[]",
        "{\"amount\":0,\"merchant\":\"TEST\",\"source\":\"APPLE_PAY\"}",
        "{\"amount\":-1,\"merchant\":\"TEST\",\"source\":\"APPLE_PAY\"}",
        "{\"amount\":1.5,\"merchant\":\"TEST\",\"source\":\"APPLE_PAY\"}",
        "{\"amount\":1000000000000,\"merchant\":\"TEST\",\"source\":\"APPLE_PAY\"}",
        "{\"amount\":5000,\"merchant\":\"   \",\"source\":\"APPLE_PAY\"}",
        "{\"amount\":5000,\"source\":\"APPLE_PAY\"}",
        "{\"amount\":5000,\"merchant\":\"TEST\"}",
        "{\"amount\":5000,\"merchant\":\"TEST\",\"source\":\"UNKNOWN\"}"
    })
    void rejectsInvalidPayment(String body) throws Exception {
        assertEquals(400, post(body).statusCode());
    }
}
