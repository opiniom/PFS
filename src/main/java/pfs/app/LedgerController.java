package pfs.app;

import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@org.springframework.context.annotation.Profile("!legacy-test")
@RestController
public class LedgerController {
    private final LedgerService service;
    private final IngestionService ingestion;
    public LedgerController(LedgerService service,IngestionService ingestion){this.service=service;this.ingestion=ingestion;}
    public record View(Long id,BigDecimal amount,String merchant,String kind,String category,String source,Instant occurredAt,Instant receivedAt,String note,boolean settled,long version,boolean deleted,Instant capturedAt,String timeBasis,boolean duplicateSuspected,Long duplicateOfId){
        static View of(Models.Entry e){return new View(e.id,e.amount,e.merchant,e.kind,e.category,e.source,e.occurredAt,e.receivedAt,e.note,e.settled,e.version,e.deleted,e.capturedAt,e.timeBasis,e.duplicateSuspected,e.duplicateOfId);}
    }
    public record Receipt(String status,Long id,BigDecimal amount,String merchant,String source,Instant receivedAt,boolean duplicate,boolean deleted,Instant capturedAt,String timeBasis,boolean duplicateSuspected,Long duplicateOfId){}
    private Receipt receipt(LedgerService.Result result){var e=result.entry();return new Receipt("RECEIVED",e.id,e.amount,e.merchant,e.source,e.receivedAt,result.duplicate(),e.deleted,e.capturedAt,e.timeBasis,e.duplicateSuspected,e.duplicateOfId);}
    @PostMapping("/api/transactions") public Receipt create(@AuthenticationPrincipal UserPrincipal user,@RequestBody LedgerService.Command request){return receipt(service.create(user.id(),"manual",request,false));}
    @PostMapping("/api/ingest") public Receipt ingest(@AuthenticationPrincipal UserPrincipal user,HttpServletRequest servlet,@RequestBody IngestionRequest request){return receipt(ingestion.receive(user.id(),(Long)servlet.getAttribute("deviceId"),request));}
    public record Page(List<View> items,int page,int size,long totalElements,int totalPages){}
    @GetMapping("/api/transactions") public Page list(@AuthenticationPrincipal UserPrincipal user,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,@RequestParam(required=false) String month,@RequestParam(required=false) String category,@RequestParam(defaultValue="false") boolean unsettled){
        if(page<0 || size<1 || size>100)throw Checks.bad("페이지 크기는 1~100이어야 합니다.");
        var all=month==null?service.all(user.id()):service.monthEntries(user.id(),LedgerService.month(month));
        if(category!=null){Checks.category(category);all=all.stream().filter(e->e.category.equals(category)).toList();}
        if(unsettled)all=all.stream().filter(e->!e.settled).toList();
        long offset=(long)page*size;int from=(int)Math.min(offset,all.size()),to=Math.min(from+size,all.size());
        return new Page(all.subList(from,to).stream().map(View::of).toList(),page,size,all.size(),(all.size()+size-1)/size);
    }
    @GetMapping("/api/transactions/{id}") public View find(@AuthenticationPrincipal UserPrincipal user,@PathVariable Long id){return View.of(service.find(user.id(),id));}
    @PutMapping("/api/transactions/{id}") public View edit(@AuthenticationPrincipal UserPrincipal user,@PathVariable Long id,@RequestBody LedgerService.Edit request){return View.of(service.edit(user.id(),id,request));}
    @DeleteMapping("/api/transactions/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void delete(@AuthenticationPrincipal UserPrincipal user,@PathVariable Long id){service.delete(user.id(),id);}
    public record Settlement(boolean settled){}
    @PatchMapping("/api/transactions/{id}/settlement") public View settle(@AuthenticationPrincipal UserPrincipal user,@PathVariable Long id,@RequestBody Settlement request){return View.of(service.settle(user.id(),id,request.settled()));}
}
