package pfs.app;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.mock.web.MockHttpSession;
import tools.jackson.databind.*;
import tools.jackson.databind.json.JsonMapper;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class AppIntegrationTests {
    @Autowired WebApplicationContext context;
    @Autowired Accounts accounts; @Autowired Devices devices; @Autowired Entries entries;
    @Autowired PasswordEncoder encoder;
    MockMvc mvc; UserPrincipal alice,bob; JsonMapper json=JsonMapper.builder().build();
    static String passwordHash;
    @BeforeEach void setup(){
        mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        if(passwordHash==null)passwordHash=encoder.encode("SyntheticPass123!");
        alice=createUser();bob=createUser();
    }
    UserPrincipal createUser(){var a=new Models.Account();a.email=UUID.randomUUID()+"@example.test";a.displayName="가상 사용자";a.passwordHash=passwordHash;a=accounts.saveAndFlush(a);return new UserPrincipal(a.id,a.email,a.passwordHash);}
    JsonNode body(MvcResult result){return json.readTree(result.getResponse().getContentAsByteArray());}
    String json(Object value){return json.writeValueAsString(value);}
    MvcResult send(String method,String path,UserPrincipal who,Object payload,int status)throws Exception{
        var request=request(org.springframework.http.HttpMethod.valueOf(method),path).with(user(who)).with(csrf());
        if(payload!=null)request.contentType("application/json").content(json(payload));
        return mvc.perform(request).andExpect(status().is(status)).andReturn();
    }
    Map<String,Object> payment(String event){var m=new HashMap<String,Object>();m.put("amount",5000);m.put("merchant","TEST SHOP");m.put("source","MANUAL");m.put("eventId",event);m.put("category","FOOD");return m;}
    long entry(UserPrincipal who,String event)throws Exception{return body(send("POST","/api/transactions",who,payment(event),200)).get("id").asLong();}
    @Test void anonymousCannotReadOrWriteLedger()throws Exception{
        mvc.perform(get("/api/transactions")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/transactions").with(csrf()).contentType("application/json").content(json(payment("a")))).andExpect(status().isUnauthorized());
    }
    @Test void browserWriteRequiresCsrfToken()throws Exception{
        mvc.perform(post("/api/transactions").with(user(alice)).contentType("application/json").content(json(payment("b")))).andExpect(status().isForbidden());
    }
    @Test void registrationLoginAndLogoutWorkWithRealSession()throws Exception{
        String email=UUID.randomUUID()+"@example.test";
        mvc.perform(post("/api/auth/register").with(csrf()).contentType("application/json").content(json(Map.of("email",email,"password","SyntheticPass123!","name","가입 테스트")))).andExpect(status().isCreated()).andExpect(jsonPath("$.passwordHash").doesNotExist());
        assertNotEquals("SyntheticPass123!",accounts.findByEmail(email).orElseThrow().passwordHash);
        var login=mvc.perform(post("/api/auth/login").with(csrf()).param("username",email).param("password","SyntheticPass123!")).andExpect(status().isOk()).andReturn();
        var session=(MockHttpSession)login.getRequest().getSession(false);assertNotNull(session);
        mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email));
        mvc.perform(post("/api/auth/logout").session(session).with(csrf())).andExpect(status().isNoContent());
        assertTrue(session.isInvalid());
    }
    @Test void rejectsWeakPasswordAndDuplicateAccount()throws Exception{
        mvc.perform(post("/api/auth/register").with(csrf()).contentType("application/json").content(json(Map.of("email","x@example.test","password","short","name","TEST")))).andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/register").with(csrf()).contentType("application/json").content(json(Map.of("email",alice.email(),"password","SyntheticPass123!","name","TEST")))).andExpect(status().isConflict());
        mvc.perform(post("/api/auth/login").with(csrf()).param("username",alice.email()).param("password","wrong")).andExpect(status().isUnauthorized());
    }
    @Test void differentUsersCannotReadEditDeleteOrSettleEachOthersEntries()throws Exception{
        long id=entry(alice,"owned");
        send("GET","/api/transactions/"+id,bob,null,404);
        send("PUT","/api/transactions/"+id,bob,Map.of("amount",1,"merchant","OTHER","occurredAt",Instant.now().toString(),"version",0),404);
        send("DELETE","/api/transactions/"+id,bob,null,404);
        send("PATCH","/api/transactions/"+id+"/settlement",bob,Map.of("settled",true),404);
        assertEquals(0,body(send("GET","/api/transactions",bob,null,200)).get("totalElements").asInt());
    }
    @Test void idempotencyIsScopedPerOwnerAndSurvivesEditsAndDeletion()throws Exception{
        long id=entry(alice,"same");long other=entry(bob,"same");assertNotEquals(id,other);
        assertTrue(body(send("POST","/api/transactions",alice,payment("same"),200)).get("duplicate").asBoolean());
        var edit=Map.of("amount",6000,"merchant","EDITED","kind","EXPENSE","category","CAFE","occurredAt",Instant.now().toString(),"version",0);
        send("PUT","/api/transactions/"+id,alice,edit,200);
        send("PUT","/api/transactions/"+id,alice,edit,409);
        assertTrue(body(send("POST","/api/transactions",alice,payment("same"),200)).get("duplicate").asBoolean());
        send("DELETE","/api/transactions/"+id,alice,null,204);
        var retry=body(send("POST","/api/transactions",alice,payment("same"),200));assertTrue(retry.get("duplicate").asBoolean());assertTrue(retry.get("deleted").asBoolean());
        assertEquals(0,body(send("GET","/api/transactions",alice,null,200)).get("totalElements").asInt());
    }
    @Test void conflictsDoNotOverwriteAndInvalidInputDoesNotPersist()throws Exception{
        entry(alice,"conflict");var changed=payment("conflict");changed.put("amount",6000);send("POST","/api/transactions",alice,changed,409);
        changed.put("eventId","invalid");changed.put("amount",-1);send("POST","/api/transactions",alice,changed,400);
        changed.put("amount",100);changed.put("category","BAD");send("POST","/api/transactions",alice,changed,400);
        assertEquals(1,body(send("GET","/api/transactions",alice,null,200)).get("totalElements").asInt());
    }
    @Test void concurrentDuplicatesHaveOneWinner()throws Exception{
        var pool=Executors.newFixedThreadPool(4);var ready=new CountDownLatch(4);var start=new CountDownLatch(1);
        try{List<Future<JsonNode>> futures=new ArrayList<>();for(int i=0;i<4;i++)futures.add(pool.submit(()->{ready.countDown();assertTrue(start.await(10,TimeUnit.SECONDS));return body(send("POST","/api/transactions",alice,payment("parallel"),200));}));assertTrue(ready.await(10,TimeUnit.SECONDS));start.countDown();Set<Long> ids=new HashSet<>();int winners=0;for(var f:futures){var r=f.get(20,TimeUnit.SECONDS);ids.add(r.get("id").asLong());if(!r.get("duplicate").asBoolean())winners++;}assertEquals(1,ids.size());assertEquals(1,winners);}finally{start.countDown();pool.shutdownNow();}
    }
    @Test void tokenIsHashedRevocableAndOnlyAllowsIngestion()throws Exception{
        var created=body(send("POST","/api/devices",alice,Map.of("name","TEST PHONE"),200));String token=created.get("token").asText();long id=created.get("id").asLong();
        assertEquals(Checks.hash(token),devices.findById(id).orElseThrow().tokenHash);
        var p=payment("phone-event");p.put("source","APPLE_PAY");
        mvc.perform(post("/api/ingest").header("Authorization","Bearer "+token).contentType("application/json").content(json(p))).andExpect(status().isOk());
        mvc.perform(post("/api/ingest").header("Authorization","Bearer "+token).contentType("application/json").content(json(p))).andExpect(status().isOk()).andExpect(jsonPath("$.duplicate").value(true));
        mvc.perform(get("/api/transactions").header("Authorization","Bearer "+token)).andExpect(status().isUnauthorized());
        send("DELETE","/api/devices/"+id,bob,null,404);send("DELETE","/api/devices/"+id,alice,null,204);
        mvc.perform(post("/api/ingest").header("Authorization","Bearer "+token).contentType("application/json").content(json(p))).andExpect(status().isUnauthorized());
    }
    @Test void iosNotificationRetriesAreIsolatedAndConflictSafe()throws Exception{
        var token=body(send("POST","/api/devices",alice,Map.of("name","iPhone TEST"),200)).get("token").asText();
        var p=payment("ios-test-001");p.put("source","IOS_NOTIFICATION");
        for(boolean duplicate:List.of(false,true)){
            mvc.perform(post("/api/ingest").header("Authorization","Bearer "+token).contentType("application/json").content(json(p)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.source").value("IOS_NOTIFICATION")).andExpect(jsonPath("$.duplicate").value(duplicate));
        }
        assertEquals(1,entries.findByOwnerIdAndDeletedFalseOrderByOccurredAtDescIdDesc(alice.id()).size());
        assertEquals(0,entries.findByOwnerIdAndDeletedFalseOrderByOccurredAtDescIdDesc(bob.id()).size());
        p.put("amount",6000);
        mvc.perform(post("/api/ingest").header("Authorization","Bearer "+token).contentType("application/json").content(json(p))).andExpect(status().isConflict());
    }
    @Test void ingestionDoesNotAcceptSessionOrMissingCaptureAndEventId()throws Exception{
        mvc.perform(post("/api/ingest").with(user(alice)).contentType("application/json").content(json(payment("session")))).andExpect(status().isForbidden());
        var token=body(send("POST","/api/devices",alice,Map.of("name","TEST"),200)).get("token").asText();
        mvc.perform(post("/api/ingest").header("Authorization","Bearer "+token).contentType("application/json").content("{\"amount\":5000,\"merchant\":\"TEST\",\"source\":\"APPLE_PAY\"}")).andExpect(status().isBadRequest());
    }
    @Test void summaryExcludesTransfersSubtractsRefundsAndUsesKoreanMonth()throws Exception{
        for(var kind:List.of("EXPENSE","INCOME","TRANSFER","REFUND")){var p=payment(kind);p.put("kind",kind);p.put("amount",kind.equals("REFUND")?1000:5000);p.put("occurredAt","2026-01-31T15:00:00Z");send("POST","/api/transactions",alice,p,200);}
        var summary=body(send("GET","/api/summary?month=2026-02",alice,null,200));assertEquals(4000,summary.get("expense").asInt());assertEquals(5000,summary.get("income").asInt());assertEquals(1000,summary.get("balance").asInt());
        assertEquals(0,body(send("GET","/api/summary?month=2026-01",alice,null,200)).get("expense").asInt());
    }
    @Test void budgetAndGoalsArePrivateAndCalculatedWithoutAi()throws Exception{
        String month=YearMonth.now(LedgerService.ZONE).toString();send("PUT","/api/budgets/"+month,alice,Map.of("amount",10000),200);entry(alice,"budget");
        assertEquals(5000,body(send("GET","/api/summary",alice,null,200)).get("remainingBudget").asInt());assertTrue(body(send("GET","/api/summary",bob,null,200)).get("budget").isNull());
        var g=body(send("POST","/api/goals",alice,Map.of("title","TEST GOAL","targetAmount",10000,"savedAmount",1000,"targetDate",LocalDate.now(LedgerService.ZONE).toString()),200));assertEquals(9000,g.get("monthlyRequired").asInt());
        send("DELETE","/api/goals/"+g.get("id").asLong(),bob,null,404);assertEquals(0,body(send("GET","/api/goals",bob,null,200)).size());
        assertEquals("RULE_BASED",body(send("GET","/api/coaching",alice,null,200)).get("mode").asText());
    }
    @Test void settlementsCarryPreviousDaysAndRecurringIsIdempotent()throws Exception{
        var p=payment("old");p.put("occurredAt",Instant.now().minusSeconds(172800).toString());long id=body(send("POST","/api/transactions",alice,p,200)).get("id").asLong();
        assertEquals(1,body(send("GET","/api/summary",alice,null,200)).get("overdue").asInt());
        send("PATCH","/api/transactions/"+id+"/settlement",alice,Map.of("settled",true),200);
        assertEquals(0,body(send("GET","/api/transactions?unsettled=true",alice,null,200)).get("totalElements").asInt());
        var r=Map.of("merchant","RENT TEST","amount",1000,"kind","EXPENSE","category","HOUSING","dayOfMonth",1,"startsOn",LocalDate.now(LedgerService.ZONE).withDayOfMonth(1).toString());
        send("POST","/api/recurring",alice,r,200);assertEquals(1,body(send("POST","/api/recurring/apply",alice,null,200)).get("added").asInt());assertEquals(0,body(send("POST","/api/recurring/apply",alice,null,200)).get("added").asInt());
    }
    @Test void paginationAndStaticAssetsAreServed()throws Exception{
        entry(alice,"one");entry(alice,"two");var page=body(send("GET","/api/transactions?size=1&page=1",alice,null,200));assertEquals(2,page.get("totalElements").asInt());assertEquals(1,page.get("items").size());send("GET","/api/transactions?size=0",alice,null,400);
        mvc.perform(get("/")).andExpect(status().isOk()).andExpect(header().exists("Content-Security-Policy"));mvc.perform(get("/manifest.webmanifest")).andExpect(status().isOk());
    }
    @Test void dailySettlementPreferenceIsPrivateAndValidated()throws Exception{
        send("PUT","/api/preferences",alice,Map.of("settlementTime","00:00"),200);
        assertEquals("21:00",body(send("GET","/api/preferences",bob,null,200)).get("settlementTime").asText());
        send("PUT","/api/preferences",alice,Map.of("settlementTime","25:99"),400);
        entry(alice,"daily-reminder");assertTrue(body(send("GET","/api/settlement/status",alice,null,200)).get("due").asBoolean());
    }
}
