package pfs.app;

import java.text.Normalizer;
import java.time.*;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IngestionService {
    public static final long DUPLICATE_WINDOW_SECONDS=120;
    private final Accounts accounts;
    private final Entries entries;
    private final LedgerService ledger;
    public IngestionService(Accounts accounts,Entries entries,LedgerService ledger) {
        this.accounts=accounts;this.entries=entries;this.ledger=ledger;
    }

    // A database row lock serializes ingestion for the same owner across devices and JVMs.
    // No eventId means no reliable identity: keep every request, flag similar captures.
    @Transactional(timeout=30)
    public LedgerService.Result receive(Long owner,Long deviceId,IngestionRequest request) {
        Instant captured=request.captureTime();
        accounts.lockForIngestion(owner).orElseThrow(Checks::missing);
        var command=new LedgerService.Command(request.amount(),request.merchant(),request.source(),
            request.eventId(),request.kind(),request.category(),
            request.occurredAt()!=null?request.occurredAt():captured,request.note());
        var result=ledger.create(owner,"device:"+deviceId,command,true,captured);
        if(result.duplicate())return result;
        var entry=result.entry();
        entry.capturedAt=captured;
        entry.timeBasis=request.occurredAt()!=null?"OCCURRED_AT":captured!=null?"CAPTURED_AT":"RECEIVED_AT";
        if(captured!=null) {
            String merchant=Normalizer.normalize(entry.merchant,Normalizer.Form.NFKC)
                .replaceAll("\\s+"," ").strip().toLowerCase(Locale.ROOT);
            String group=Checks.hash(owner+"\u0000"+entry.source+"\u0000"+entry.kind+"\u0000"+entry.amount+"\u0000"+merchant);
            var candidate=entries.findFirstByOwnerIdAndCaptureGroupAndCapturedAtBetweenAndDeletedFalseOrderByIdAsc(
                owner,group,captured.minusSeconds(DUPLICATE_WINDOW_SECONDS),captured.plusSeconds(DUPLICATE_WINDOW_SECONDS));
            entry.captureGroup=group;
            if(candidate.isPresent()) {
                entry.duplicateSuspected=true;
                entry.duplicateOfId=candidate.get().id;
            }
        }
        return new LedgerService.Result(entries.saveAndFlush(entry),false);
    }
}
