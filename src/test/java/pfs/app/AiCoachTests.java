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
    @Test void disabledOrCloudOrNoConsentNeverCallsProvider() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var env = new MockEnvironment().withProperty("pfs.ai.enabled","false");
        var service = new AiCoach(env,builder.build());
        assertTrue(service.explain(true,summary()).isEmpty());
        env.setProperty("pfs.ai.enabled","true");
        assertEquals(400,assertThrows(ResponseStatusException.class,
            () -> service.explain(false,summary())).getStatusCode().value());
        env.setProperty("pfs.ai.model","qwen3:cloud");
        assertFalse(service.available());
        server.verify();
    }

    @Test void sendsOnlyAggregateDataAndReadsResponse() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://127.0.0.1:11434/api/chat"))
            .andExpect(headerDoesNotExist("Authorization"))
            .andExpect(jsonPath("$.model").value("qwen3:14b"))
            .andExpect(jsonPath("$.think").value(false))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("미설정")))
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("10000"))))
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("merchant"))))
            .andRespond(withSuccess("{\"done\":true,\"message\":{\"content\":\"가상 요약입니다.\"}}",org.springframework.http.MediaType.APPLICATION_JSON));
        assertEquals("가상 요약입니다.",new AiCoach(new MockEnvironment(),builder.build()).explain(true,summary()).orElseThrow());
        server.verify();
    }

    @Test void failureReturnsExistingRules() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://127.0.0.1:11434/api/chat"))
            .andExpect(jsonPath("$.model").value("qwen3:8b")).andRespond(withServerError());
        var service = new AiCoach(new MockEnvironment().withProperty("pfs.ai.model","qwen3:8b"),builder.build());
        var planning = org.mockito.Mockito.mock(PlanningController.class);
        var user = org.mockito.Mockito.mock(UserPrincipal.class);
        org.mockito.Mockito.when(planning.summarize(user.id(), java.time.YearMonth.of(2026,12))).thenReturn(summary());
        org.mockito.Mockito.when(planning.coaching(user,"2026-12")).thenReturn(Map.of("messages",java.util.List.of("가상 조언")));
        var result = new AiController(service,planning).explain(user,new AiController.Request(true,"2026-12"));
        assertEquals("RULE_BASED",result.get("mode"));
        assertTrue(result.get("text").contains("가상 조언"));
        server.verify();
    }
    @Test void incompleteOrInvalidAnswersFallBack() {
        for (String body : java.util.List.of("{}", "not JSON",
                "{\"done\":true,\"message\":{\"content\":\"예산을 초과했어요.\"}}",
                "{\"done\":true,\"message\":{\"content\":\"100원 더 쓰세요.\"}}",
                "{\"done\":true,\"message\":{\"content\":\" \"}}",
                "{\"done\":false,\"message\":{\"content\":\"미완성\"}}",
                "{\"done\":true,\"done_reason\":\"length\",\"message\":{\"content\":\"미완성\"}}")) {
            var builder = RestClient.builder();
            var server = MockRestServiceServer.bindTo(builder).build();
            server.expect(requestTo("http://127.0.0.1:11434/api/chat"))
                .andRespond(withSuccess(body,org.springframework.http.MediaType.APPLICATION_JSON));
            assertTrue(new AiCoach(new MockEnvironment(),builder.build()).explain(true,summary()).isEmpty());
            server.verify();
        }
    }
    @Test void weeklyFailureSendsOnlyDerivedSignalsAndReturnsEmpty(){
        var builder=RestClient.builder();
        var server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://127.0.0.1:11434/api/chat"))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("주간 저축 부족")))
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("987654"))))
            .andRespond(withServerError());
        var n=new BigDecimal("987654");
        var plan=new WeeklyController.Plan(n,2,n,n,n,n,n,n,"현재 흐름으로 부족");
        var report=new WeeklyController.Report(null,null,1,n,n,n,Map.of(),null,null,1,java.util.List.of("CAFE"),plan,"");
        assertTrue(new AiCoach(new MockEnvironment(),builder.build()).weekly(report).isEmpty());
        server.verify();
    }
}
