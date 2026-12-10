package pfs.app;

import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class AiCoachTests {
    PlanningController.Summary summary(){return new PlanningController.Summary("2026-12",new BigDecimal("10000"),new BigDecimal("3000"),new BigDecimal("7000"),null,null,Map.of("FOOD",new BigDecimal("3000")),0,0);}
    @Test void disabledAndNoConsentNeverMakeNetworkRequests(){
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();var service=new AiCoach(new MockEnvironment(),builder.build());
        assertFalse(service.available());assertEquals(400,assertThrows(ResponseStatusException.class,()->service.explain(false,summary())).getStatusCode().value());assertEquals(503,assertThrows(ResponseStatusException.class,()->service.explain(true,summary())).getStatusCode().value());server.verify();
    }
    @Test void sendsOnlyAggregateDataAndReadsResponseWithMockProvider(){
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://api.openai.com/v1/responses")).andExpect(header("Authorization","Bearer test-key"))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("\"store\":false")))
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("merchant"))))
            .andRespond(withSuccess("{\"output\":[{\"content\":[{\"type\":\"output_text\",\"text\":\"가상 요약입니다.\"}]}]}",org.springframework.http.MediaType.APPLICATION_JSON));
        var env=new MockEnvironment().withProperty("pfs.ai.enabled","true").withProperty("pfs.ai.key","test-key").withProperty("pfs.ai.model","test-model");
        assertEquals("가상 요약입니다.",new AiCoach(env,builder.build()).explain(true,summary()));server.verify();
    }
    @Test void providerFailureDoesNotLeakKeyOrResponse(){
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();server.expect(requestTo("https://api.openai.com/v1/responses")).andRespond(withServerError());
        var env=new MockEnvironment().withProperty("pfs.ai.enabled","true").withProperty("pfs.ai.key","secret-test").withProperty("pfs.ai.model","test-model");
        var error=assertThrows(ResponseStatusException.class,()->new AiCoach(env,builder.build()).explain(true,summary()));assertEquals(502,error.getStatusCode().value());assertFalse(error.toString().contains("secret-test"));server.verify();
    }
}
