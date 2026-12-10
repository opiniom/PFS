package pfs.app;

import java.time.*;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class SettlementController {
    private final Accounts accounts; private final LedgerService ledger;
    public SettlementController(Accounts accounts,LedgerService ledger){this.accounts=accounts;this.ledger=ledger;}
    public record Preferences(String settlementTime){}
    @GetMapping("/preferences") public Preferences get(@AuthenticationPrincipal UserPrincipal user){return new Preferences(accounts.findById(user.id()).orElseThrow(Checks::missing).settlementTime);}
    @PutMapping("/preferences") public Preferences set(@AuthenticationPrincipal UserPrincipal user,@RequestBody Preferences request){
        if(request.settlementTime()==null || !request.settlementTime().matches("([01][0-9]|2[0-3]):[0-5][0-9]"))throw Checks.bad("정산 시간은 HH:mm 형식이어야 합니다.");
        var account=accounts.findById(user.id()).orElseThrow(Checks::missing);account.settlementTime=request.settlementTime();accounts.saveAndFlush(account);return request;
    }
    @GetMapping("/settlement/status") public Map<String,Object> status(@AuthenticationPrincipal UserPrincipal user){
        var now=ZonedDateTime.now(LedgerService.ZONE);String time=get(user).settlementTime();
        var pending=ledger.all(user.id()).stream().filter(e->!e.settled).toList();
        long overdue=pending.stream().filter(e->e.occurredAt.atZone(LedgerService.ZONE).toLocalDate().isBefore(now.toLocalDate())).count();
        long today=pending.stream().filter(e->e.occurredAt.atZone(LedgerService.ZONE).toLocalDate().equals(now.toLocalDate())).count();
        return Map.of("settlementTime",time,"timezone",LedgerService.ZONE.getId(),"overdue",overdue,"today",today,"due",overdue>0 || (today>0&&!now.toLocalTime().isBefore(LocalTime.parse(time))));
    }
}
