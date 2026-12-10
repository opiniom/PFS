package pfs.app;

import java.math.BigDecimal;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class LedgerService {
    public static final ZoneId ZONE=ZoneId.of("Asia/Seoul");
    private final Entries entries;
    public LedgerService(Entries entries){this.entries=entries;}
    public record Command(BigDecimal amount,String merchant,String source,String eventId,String kind,String category,Instant occurredAt,String note){}
    public record Result(Models.Entry entry,boolean duplicate){}
    public static Instant now(){return Instant.now().truncatedTo(ChronoUnit.MICROS);}
    public Result create(Long owner,String scope,Command request,boolean ingestion){
        return create(owner,scope,request,ingestion,null);
    }
    public Result create(Long owner,String scope,Command request,boolean ingestion,Instant capturedAt){
        BigDecimal amount=Checks.money(request.amount(),false);
        String merchant=Checks.text(request.merchant(),200,"가맹점"),kind=Checks.kind(request.kind()),category=Checks.category(request.category());
        String source=request.source()==null?"MANUAL":request.source();
        if(!Set.of("MANUAL","APPLE_PAY","IOS_NOTIFICATION","ANDROID_NOTIFICATION","RECURRING").contains(source)) throw Checks.bad("수집 경로를 확인해주세요.");
        if(ingestion && !Set.of("APPLE_PAY","IOS_NOTIFICATION","ANDROID_NOTIFICATION").contains(source)) throw Checks.bad("기기 수집 경로가 필요합니다.");
        String event=request.eventId();
        if(event!=null && !event.matches("[A-Za-z0-9._:-]{1,128}")) throw Checks.bad("전송 ID는 영문·숫자 및 . _ : - 로 구성된 1~128자여야 합니다.");
        Instant occurred=request.occurredAt()==null?now():request.occurredAt();
        if(occurred.isBefore(Instant.parse("2000-01-01T00:00:00Z")) || occurred.isAfter(Instant.now().plus(1,ChronoUnit.DAYS))) throw Checks.bad("거래 시각을 확인해주세요.");
        if(request.note()!=null && request.note().length()>500) throw Checks.bad("메모는 500자 이하여야 합니다.");
        String key=event==null?null:Checks.hash(owner+"|"+scope+"|"+source+"|"+event);
        String fingerprint=Checks.hash(amount+"\u0000"+merchant+"\u0000"+kind+"\u0000"+category+"\u0000"+Objects.toString(request.occurredAt(),"")+"\u0000"+Objects.toString(request.note(),"")+(capturedAt==null?"":"\u0000capturedAt="+capturedAt));
        if(key!=null){var existing=entries.findByDedupKey(key);if(existing.isPresent())return replay(existing.get(),fingerprint);}
        var e=new Models.Entry();e.ownerId=owner;e.amount=amount;e.merchant=merchant;e.kind=kind;e.category=category;e.source=source;e.occurredAt=occurred;e.receivedAt=now();e.note=request.note();e.dedupKey=key;e.payloadHash=fingerprint;
        try{return new Result(entries.saveAndFlush(e),false);}catch(DataIntegrityViolationException ex){
            if(key==null)throw ex;var existing=entries.findByDedupKey(key);if(existing.isEmpty())throw ex;return replay(existing.get(),fingerprint);
        }
    }
    private Result replay(Models.Entry e,String fingerprint){if(!Objects.equals(e.payloadHash,fingerprint))throw new ResponseStatusException(HttpStatus.CONFLICT,"같은 전송 ID에 다른 내용이 있습니다.");return new Result(e,true);}
    public Models.Entry find(Long owner,Long id){return entries.findByIdAndOwnerIdAndDeletedFalse(id,owner).orElseThrow(Checks::missing);}
    public List<Models.Entry> all(Long owner){return entries.findByOwnerIdAndDeletedFalseOrderByOccurredAtDescIdDesc(owner);}
    public static YearMonth month(String value){try{return value==null?YearMonth.now(ZONE):YearMonth.parse(value);}catch(Exception ex){throw Checks.bad("월은 YYYY-MM 형식이어야 합니다.");}}
    public List<Models.Entry> monthEntries(Long owner,YearMonth month){return all(owner).stream().filter(e->YearMonth.from(e.occurredAt.atZone(ZONE)).equals(month)).toList();}
    public record Edit(BigDecimal amount,String merchant,String kind,String category,Instant occurredAt,String note,long version){}
    @Transactional public Models.Entry edit(Long owner,Long id,Edit request){
        var e=find(owner,id);if(e.version!=request.version())throw new ResponseStatusException(HttpStatus.CONFLICT,"다른 곳에서 수정되었습니다. 새로고침해주세요.");
        e.amount=Checks.money(request.amount(),false);e.merchant=Checks.text(request.merchant(),200,"가맹점");e.kind=Checks.kind(request.kind());e.category=Checks.category(request.category());
        if(request.occurredAt()==null || request.occurredAt().isBefore(Instant.parse("2000-01-01T00:00:00Z")) || request.occurredAt().isAfter(Instant.now().plus(1,ChronoUnit.DAYS)))throw Checks.bad("거래 시각을 확인해주세요.");
        if(request.note()!=null && request.note().length()>500)throw Checks.bad("메모는 500자 이하여야 합니다.");
        e.occurredAt=request.occurredAt();e.note=request.note();return entries.saveAndFlush(e);
    }
    @Transactional public void delete(Long owner,Long id){var e=find(owner,id);e.deleted=true;entries.saveAndFlush(e);}
    @Transactional public Models.Entry settle(Long owner,Long id,boolean settled){var e=find(owner,id);e.settled=settled;return entries.saveAndFlush(e);}
}
