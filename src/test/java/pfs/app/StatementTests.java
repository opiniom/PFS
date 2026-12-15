package pfs.app;

import java.util.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.JsonNode;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties="pfs.ai.enabled=false")
@ActiveProfiles("test")
class StatementTests {
    @Autowired WebApplicationContext context;
    @Autowired Accounts accounts;
    @Autowired LedgerService ledger;
    @Autowired Goals goals;
    MockMvc mvc;
    UserPrincipal alice,bob;
    MockHttpSession session=new MockHttpSession();
    JsonMapper json=JsonMapper.builder().build();
    byte[] sample;
    static final String BASE="/api/statements";

    UserPrincipal account(){
        var a=new Models.Account();
        a.displayName="Synthetic";a.email=UUID.randomUUID()+"@example.test";a.passwordHash="disabled";
        a=accounts.saveAndFlush(a);return new UserPrincipal(a.id,a.email,a.passwordHash);
    }
    @BeforeEach void setup() throws Exception {
        mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        alice=account();bob=account();
        try(var stream=getClass().getResourceAsStream("/static/example.csv")){sample=stream.readAllBytes();}
    }
    JsonNode preview(MockHttpSession s,UserPrincipal who,byte[] input,int code) throws Exception {
        return json.readTree(mvc.perform(post(BASE+"/preview").session(s).with(user(who)).with(csrf())
            .contentType("text/csv").content(input)).andExpect(status().is(code)).andReturn().getResponse().getContentAsByteArray());
    }
    JsonNode send(String url,UserPrincipal who,Object payload,int code) throws Exception{
        var req=payload==null?get(url):post(url).contentType("application/json").content(json.writeValueAsBytes(payload));
        var resp=mvc.perform(req.session(session).with(user(who)).with(csrf())).andExpect(status().is(code)).andReturn().getResponse();
        return code==200?json.readTree(resp.getContentAsByteArray()):null;
    }
    Object confirm(JsonNode draft){return Map.of("id",draft.get("id"),"confirmed",true,"rows",draft.get("rows"));}

    @Test void reviewEditReplayAndIsolation() throws Exception{
        var d=preview(session,alice,sample,200);
        assertTrue(ledger.all(alice.id()).isEmpty());
        assertEquals(10,d.get("rows").size());
        assertEquals("가상식당, 본점",d.at("/rows/2/merchant").asString());
        assertEquals("FOOD",d.at("/rows/2/category").asString());
        send(BASE+"/confirm",bob,confirm(d),400);
        send(BASE+"/confirm",alice,Map.of("id",d.get("id"),"rows",d.get("rows"),"confirmed",false),400);
        d.at("/rows/2").asObject().put("merchant","수정한 거래처");
        assertEquals(10,send(BASE+"/confirm",alice,confirm(d),200).get("added").asInt());
        assertTrue(ledger.all(alice.id()).stream().anyMatch(e->"수정한 거래처".equals(e.merchant)));
        assertEquals(0,send(BASE+"/confirm",alice,confirm(d),200).get("added").asInt());
        assertEquals(10,preview(session,alice,sample,200).get("duplicates").size());
        assertEquals(0,preview(session,bob,sample,200).get("duplicates").size());
        assertTrue(ledger.all(bob.id()).isEmpty());
    }

    @Test void invalidCorrectionOrExpiredDraftCannotPartiallySave() throws Exception{
        var d=preview(session,alice,sample,200);
        d.at("/rows/9").asObject().put("amount",-10);
        send(BASE+"/confirm",alice,confirm(d),400);
        var fresh=preview(session,alice,sample,200);
        send(BASE+"/confirm",alice,confirm(d),400);
        fresh.at("/rows/1").asObject().put("institution","변경");
        send(BASE+"/confirm",alice,confirm(fresh),400);
        assertTrue(ledger.all(alice.id()).isEmpty());
    }

    @Test void duplicateInFileAndConcurrentSubmissions() throws Exception{
        String line="\nA,ref,2025-01-01 00:00:00,100,cafe,OUT,EXPENSE,CAFE";
        var d=preview(session,alice,(SyntheticCsv.HEADER+line+line).getBytes(),200);
        assertEquals(1,d.get("duplicates").size());
        var pool=Executors.newFixedThreadPool(2);
        try{
            var go=new CountDownLatch(1);
            Callable<Integer> save=()->{go.await();return send(BASE+"/confirm",alice,confirm(d),200).get("added").asInt();};
            var a=pool.submit(save);var b=pool.submit(save);go.countDown();
            assertEquals(1,a.get(20,TimeUnit.SECONDS)+b.get(20,TimeUnit.SECONDS));
        }finally{pool.shutdownNow();}
        assertEquals(1,ledger.all(alice.id()).size());
    }

    @Test void rejectsBadFilesAndSensitiveAliases() throws Exception{
        preview(session,alice,new byte[]{-1},400);
        preview(session,alice,new byte[524289],400);
        preview(session,alice,"unknown\nbad".getBytes(),400);
        String row="A,,2025-01-01 00:00:00,200,cafe,OUT,EXPENSE,CAFE";
        for(String bad:List.of(row.replace("01-01","02-30"),row.replace("200,","0,"),
            row.replace("cafe","123-456-789"),row.replace("OUT","IN"),row.replace("cafe","\"open"),
            row.replace("200,","1.5,"),row.replace("2025","2999"),row.replace("cafe","=SUM(A1)"))){
            preview(session,alice,(SyntheticCsv.HEADER+"\n"+bad).getBytes(),400);
        }
    }

    @Test void closedChannelsAndCsrf() throws Exception{
        mvc.perform(post(BASE+"/preview").with(user(alice)).contentType("text/csv").content(sample))
            .andExpect(status().isForbidden());
        mvc.perform(post(BASE+"/preview").with(csrf()).contentType("text/csv").content(sample))
            .andExpect(status().isUnauthorized());
        send("/api/devices",alice,null,404);
        send("/api/ingest",alice,Map.of(),404);
        send("/api/transactions",alice,Map.of("amount",100,"merchant","test","source","APPLE_PAY"),400);
    }

    @Test void weeklyPlanExcludesInternalMovesAndGuardsGoal() throws Exception{
        var d=preview(session,alice,sample,200);
        send(BASE+"/confirm",alice,confirm(d),200);
        var goal=new Models.Goal();goal.ownerId=alice.id();goal.title="목표";
        goal.savedAmount=new BigDecimal("100000");goal.targetAmount=new BigDecimal("700000");
        goal.targetDate=LocalDate.now(LedgerService.ZONE).plusDays(14);
        var id=goals.saveAndFlush(goal).id;
        var url="/api/weekly?date=2026-12-13&goalId="+id;
        send(url,bob,null,404);
        var w=send(url,alice,null,200);
        assertEquals(40500,w.get("expense").asInt());
        assertEquals(259500,w.get("net").asInt());
        assertEquals(28500,w.get("change").asInt());
        assertEquals(1,w.get("repeatedMerchants").asInt());
        assertEquals(9500,w.at("/categories/CAFE").asInt());
        assertEquals(40500,w.at("/plan/shortfall").asInt());
        assertEquals(0,w.at("/plan/limit").asInt());
        assertEquals(72900,w.at("/plan/reducedGap").asInt());
        var c=send("/api/weekly/coach",alice,Map.of("date","2026-12-13","goalId",id,"consent",true),200);
        assertEquals("RULE_BASED",c.get("mode").asString());
        assertEquals(10,ledger.all(alice.id()).size());
    }
    @Test void conflictingReferenceRejectedAndNoReferenceMatchesNormalizedRow() throws Exception{
        String head=SyntheticCsv.HEADER+"\n";
        String row="bank,key,2025-01-01 00:00:00,500,cafe,OUT,EXPENSE,CAFE";
        String conflict=row.replace("500","600");
        preview(session,alice,(head+row+"\n"+conflict).getBytes(),400);
        var d=preview(session,alice,(head+row+"\n"+row.replace(",key,",",,")).getBytes(),200);
        send(BASE+"/confirm",alice,confirm(d),200);
        preview(session,alice,(head+conflict).getBytes(),400);
        assertEquals(1,preview(session,alice,(head+row.replace(",key,",",,").replace("CAFE","OTHER")).getBytes(),200).get("duplicates").size());
        assertEquals(2,ledger.all(alice.id()).size());
    }

    @Test void confirmationNeedsSameSessionAndSupportsPartialSelection() throws Exception{
        var d=preview(new MockHttpSession(),alice,sample,200);
        send(BASE+"/confirm",alice,confirm(d),400);
        d=preview(session,alice,sample,200);
        var one=Map.of("id",d.get("id"),"confirmed",true,"rows",List.of(d.at("/rows/0")));
        assertEquals(1,send(BASE+"/confirm",alice,one,200).get("added").asInt());
        assertEquals(1,preview(session,alice,sample,200).get("duplicates").size());
    }
}
