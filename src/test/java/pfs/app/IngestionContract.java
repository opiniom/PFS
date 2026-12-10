package pfs.app;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
abstract class IngestionContract {
    @Autowired WebApplicationContext context;
    @Autowired Accounts accounts;
    @Autowired Devices devices;
    @Autowired Entries entries;
    @Autowired LedgerService ledger;
    MockMvc mvc;
    final JsonMapper json=JsonMapper.builder().build();
    Long alice,bob;
    String aliceToken,bobToken,secondDevice;
    Instant capture;

    @BeforeEach void setup(){
        mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        alice=account();bob=account();aliceToken=token(alice);bobToken=token(bob);secondDevice=token(alice);
        capture=Instant.now().minus(1,ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
    }
    Long account(){var a=new Models.Account();a.email=UUID.randomUUID()+"@example.test";a.displayName="INGEST TEST";a.passwordHash="unused-test-hash";return accounts.saveAndFlush(a).id;}
    String token(Long owner){String value=UUID.randomUUID().toString();var d=new Models.Device();d.ownerId=owner;d.name="INGEST TEST";d.tokenHash=Checks.hash(value);devices.saveAndFlush(d);return value;}
    Map<String,Object> payment(){var p=new HashMap<String,Object>();p.put("amount",5000);p.put("merchant","CU");p.put("source","APPLE_PAY");p.put("capturedAt",capture.toString());return p;}
    JsonNode sendIngest(String token,Object payload,int expected)throws Exception{
        var result=mvc.perform(post("/api/ingest").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsString(payload)))
            .andExpect(status().is(expected)).andReturn();
        return result.getResponse().getContentAsByteArray().length==0?null:json.readTree(result.getResponse().getContentAsByteArray());
    }
    List<Models.Entry> rows(Long owner){return entries.findByOwnerIdAndDeletedFalseOrderByOccurredAtDescIdDesc(owner);}

    @Test void acceptsPaidAtWithoutEventIdAndStoresCaptureMeaning()throws Exception{
        var p=payment();p.remove("capturedAt");p.put("paidAt",capture.atOffset(ZoneOffset.ofHours(9)).toString());
        var r=sendIngest(aliceToken,p,200);assertTrue(r.get("id").asLong()>0);assertFalse(r.get("duplicate").asBoolean());
        assertFalse(r.get("duplicateSuspected").asBoolean());assertEquals("CAPTURED_AT",r.get("timeBasis").asText());
        var entry=rows(alice).get(0);assertEquals(capture,entry.capturedAt);assertEquals(capture,entry.occurredAt);
        assertTrue(entry.receivedAt.isAfter(capture));assertNull(entry.dedupKey);assertNotNull(entry.captureGroup);
    }
    @Test void identicalRequestIsRetainedAndFlaggedRatherThanSilentlyDiscarded()throws Exception{
        var first=sendIngest(aliceToken,payment(),200);var second=sendIngest(aliceToken,payment(),200);
        assertNotEquals(first.get("id").asLong(),second.get("id").asLong());
        assertFalse(second.get("duplicate").asBoolean());assertTrue(second.get("duplicateSuspected").asBoolean());
        assertEquals(first.get("id").asLong(),second.get("duplicateOfId").asLong());assertEquals(2,rows(alice).size());
    }
    @Test void closeConsecutivePaymentsAreKeptAndWindowBoundaryIsInclusive()throws Exception{
        sendIngest(aliceToken,payment(),200);var near=payment();near.put("capturedAt",capture.plusSeconds(120).toString());
        assertTrue(sendIngest(aliceToken,near,200).get("duplicateSuspected").asBoolean());
        var far=payment();far.put("capturedAt",capture.plusSeconds(241).toString());
        assertFalse(sendIngest(aliceToken,far,200).get("duplicateSuspected").asBoolean());assertEquals(3,rows(alice).size());
    }
    @Test void differentAmountsMerchantsSourcesAndKindsDoNotMatch()throws Exception{
        sendIngest(aliceToken,payment(),200);
        for(var change:List.of(Map.entry("amount",(Object)6000),Map.entry("merchant",(Object)"GS25"),
                Map.entry("source",(Object)"IOS_NOTIFICATION"),Map.entry("kind",(Object)"REFUND"))){
            var p=payment();p.put(change.getKey(),change.getValue());assertFalse(sendIngest(aliceToken,p,200).get("duplicateSuspected").asBoolean());
        }
    }
    @Test void userIsolationAndCrossDeviceDetection()throws Exception{
        var first=sendIngest(aliceToken,payment(),200);assertFalse(sendIngest(bobToken,payment(),200).get("duplicateSuspected").asBoolean());
        var otherDevice=sendIngest(secondDevice,payment(),200);assertTrue(otherDevice.get("duplicateSuspected").asBoolean());
        assertEquals(first.get("id").asLong(),otherDevice.get("duplicateOfId").asLong());assertEquals(1,rows(bob).size());
    }
    @Test void timezonesAndAliasesNormalizeToSameInstant()throws Exception{
        var first=sendIngest(aliceToken,payment(),200);var p=payment();p.remove("capturedAt");p.put("paidAt",capture.atOffset(ZoneOffset.ofHours(9)).toString());
        var second=sendIngest(aliceToken,p,200);assertEquals(first.get("capturedAt"),second.get("capturedAt"));assertTrue(second.get("duplicateSuspected").asBoolean());
        p.put("capturedAt",capture.toString());sendIngest(aliceToken,p,200);
        p.put("capturedAt",capture.plusSeconds(1).toString());sendIngest(aliceToken,p,400);
    }
    @Test void rejectsInvalidDatesAndMissingMandatoryValues()throws Exception{
        for(String value:List.of("bad","2026-02-30T12:00:00+09:00","2026-12-10T12:00:00","","1999-01-01T00:00:00Z",Instant.now().plus(2,ChronoUnit.DAYS).toString())){
            var p=payment();p.put("capturedAt",value);sendIngest(aliceToken,p,400);
        }
        for(String key:List.of("amount","merchant","source","capturedAt")){
            var p=payment();p.remove(key);sendIngest(aliceToken,p,400);
        }
        var p=payment();p.put("amount",-1);sendIngest(aliceToken,p,400);p.put("amount",1.5);sendIngest(aliceToken,p,400);
        p=payment();p.put("merchant"," ");sendIngest(aliceToken,p,400);assertEquals(0,rows(alice).size());
    }
    @Test void invalidMissingAndRevokedTokenDoNotWrite()throws Exception{
        sendIngest("invalid-token",payment(),401);
        mvc.perform(post("/api/ingest").contentType("application/json").content(json.writeValueAsString(payment()))).andExpect(status().isUnauthorized());
        var d=devices.findByTokenHashAndRevokedFalse(Checks.hash(aliceToken)).orElseThrow();d.revoked=true;devices.saveAndFlush(d);
        sendIngest(aliceToken,payment(),401);assertEquals(0,rows(alice).size());
    }
    @Test void explicitEventIdRetainsStrictIdempotencyAndConflictProtection()throws Exception{
        var p=payment();p.put("eventId","legacy-event");var first=sendIngest(aliceToken,p,200);var retry=sendIngest(aliceToken,p,200);
        assertEquals(first.get("id"),retry.get("id"));assertTrue(retry.get("duplicate").asBoolean());
        p.put("capturedAt",capture.plusSeconds(1).toString());sendIngest(aliceToken,p,409);assertEquals(1,rows(alice).size());
        var old=payment();old.remove("capturedAt");old.put("eventId","old-client");
        assertEquals("RECEIVED_AT",sendIngest(aliceToken,old,200).get("timeBasis").asText());assertTrue(sendIngest(aliceToken,old,200).get("duplicate").asBoolean());
    }
    @Test void outOfOrderCapturesAndNormalizedMerchantStillMatch()throws Exception{
        var later=payment();later.put("capturedAt",capture.plusSeconds(60).toString());sendIngest(aliceToken,later,200);
        var earlier=payment();earlier.put("merchant","  cu  ");assertTrue(sendIngest(aliceToken,earlier,200).get("duplicateSuspected").asBoolean());
    }
    @Test void explicitOccurrenceIsSeparateAndCapturedFallbackIsNotClaimedAsPaymentTime()throws Exception{
        var p=payment();p.put("occurredAt",capture.minusSeconds(3600).toString());var r=sendIngest(aliceToken,p,200);
        assertEquals("OCCURRED_AT",r.get("timeBasis").asText());var entry=rows(alice).get(0);
        assertEquals(capture,entry.capturedAt);assertEquals(capture.minusSeconds(3600),entry.occurredAt);
    }
    @Test void suspectedFlagIsVisibleThroughOwnedReadApi()throws Exception{
        sendIngest(aliceToken,payment(),200);var second=sendIngest(aliceToken,payment(),200);
        mvc.perform(get("/api/transactions/"+second.get("id").asLong()).with(user(new UserPrincipal(alice,"test",""))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.duplicateSuspected").value(true)).andExpect(jsonPath("$.timeBasis").value("CAPTURED_AT"));
        mvc.perform(get("/api/transactions/"+second.get("id").asLong()).with(user(new UserPrincipal(bob,"test","")))).andExpect(status().isNotFound());
    }
    @Test void deletedCandidatesAreIgnoredAndEditsDoNotChangeOriginalCaptureMatch()throws Exception{
        var id=sendIngest(aliceToken,payment(),200).get("id").asLong();
        ledger.edit(alice,id,new LedgerService.Edit(new java.math.BigDecimal("9999"),"EDITED",null,null,capture,null,rows(alice).get(0).version));
        assertTrue(sendIngest(aliceToken,payment(),200).get("duplicateSuspected").asBoolean());
        for(var entry:rows(alice))ledger.delete(alice,entry.id);
        assertFalse(sendIngest(aliceToken,payment(),200).get("duplicateSuspected").asBoolean());
    }
    @Test void concurrentNoIdRequestsKeepAllButOnlyOneUnflagged()throws Exception{
        var responses=parallel(payment());assertEquals(6,responses.stream().map(r->r.get("id").asLong()).distinct().count());
        assertEquals(1,responses.stream().filter(r->!r.get("duplicateSuspected").asBoolean()).count());assertEquals(6,rows(alice).size());
        long original=responses.stream().filter(r->!r.get("duplicateSuspected").asBoolean()).findFirst().orElseThrow().get("id").asLong();
        assertTrue(responses.stream().filter(r->r.get("duplicateSuspected").asBoolean()).allMatch(r->r.get("duplicateOfId").asLong()==original));
    }
    @Test void concurrentExplicitIdRequestsPersistExactlyOne()throws Exception{
        var p=payment();p.put("eventId","parallel-id");var responses=parallel(p);
        assertEquals(1,responses.stream().map(r->r.get("id").asLong()).distinct().count());
        assertEquals(1,responses.stream().filter(r->!r.get("duplicate").asBoolean()).count());assertEquals(1,rows(alice).size());
    }
    List<JsonNode> parallel(Map<String,Object> p)throws Exception{
        var pool=Executors.newFixedThreadPool(6);var ready=new CountDownLatch(6);var start=new CountDownLatch(1);
        try {
            var tasks=new ArrayList<Future<JsonNode>>();
            for(int i=0;i<6;i++)tasks.add(pool.submit(()->{ready.countDown();assertTrue(start.await(15,TimeUnit.SECONDS));return sendIngest(aliceToken,p,200);}));
            assertTrue(ready.await(15,TimeUnit.SECONDS));start.countDown();var results=new ArrayList<JsonNode>();
            for(var task:tasks)results.add(task.get(40,TimeUnit.SECONDS));return results;
        }finally{start.countDown();pool.shutdownNow();}
    }
}
