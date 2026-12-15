package pfs.app;

import java.math.*;
import java.time.*;
import java.time.temporal.*;
import java.util.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import static java.math.BigDecimal.ZERO;

@RestController
@RequestMapping("/api/weekly")
public class WeeklyController {
    private final LedgerService ledger;
    private final Goals goals;
    private final AiCoach ai;
    public WeeklyController(LedgerService ledger,Goals goals,AiCoach ai){
        this.ledger=ledger; this.goals=goals; this.ai=ai;
    }

    public record Plan(BigDecimal remaining,long weeks,BigDecimal required,BigDecimal shortfall,
                       BigDecimal limit,BigDecimal projectedGap,BigDecimal potentialCut,
                       BigDecimal reducedGap,String status){}
    public record Report(LocalDate start,LocalDate end,int records,BigDecimal income,BigDecimal expense,
                         BigDecimal net,Map<String,BigDecimal> categories,BigDecimal previousExpense,
                         BigDecimal change,int repeatedMerchants,List<String> review, Plan plan,String advice){}
    public record Question(LocalDate date,Long goalId,boolean consent){}

    static class Totals {
        int count;
        BigDecimal income=ZERO,expense=ZERO;
        Map<String,BigDecimal> categories=new TreeMap<>();
        Map<String,Integer> merchants=new HashMap<>();
        void add(Models.Entry e){
            count++;
            switch(e.kind){
                case "INCOME","REMIT_IN" -> income=income.add(e.amount);
                case "EXPENSE","REMIT_OUT","REFUND" -> {
                    var amount=e.kind.equals("REFUND")?e.amount.negate():e.amount;
                    expense=expense.add(amount);
                    categories.merge(e.category,amount,BigDecimal::add);
                    if(e.kind.equals("EXPENSE")) merchants.merge(e.merchant,1,Integer::sum);
                }
                default -> { /* asset movements do not change total assets */ }
            }
        }
    }

    static Plan project(Models.Goal g,LocalDate asOf, BigDecimal income,BigDecimal expense){
        var left=g.targetAmount.subtract(g.savedAmount).max(ZERO);
        long days=ChronoUnit.DAYS.between(asOf,g.targetDate);
        long weeks=Math.max(0,(days+6)/7);
        if(weeks==0 || left.signum()==0)
            return new Plan(left,weeks,null,null,null,null,null,null,left.signum()==0?"달성":"기한 도래");
        var n=BigDecimal.valueOf(weeks);
        var required=left.divide(n,0,RoundingMode.CEILING);
        var net=income.subtract(expense);
        var gap=left.subtract(net.multiply(n)).max(ZERO);
        var cut=expense.max(ZERO).movePointLeft(1).setScale(0,RoundingMode.DOWN);
        return new Plan(left,weeks,required,required.subtract(net).max(ZERO),
            income.subtract(required).max(ZERO),gap,cut,gap.subtract(cut.multiply(n)).max(ZERO),
            gap.signum()==0?"현재 흐름으로 도달 가능":"현재 흐름으로 부족");
    }

    @GetMapping
    public Report report(@AuthenticationPrincipal UserPrincipal user,@RequestParam LocalDate date,
                         @RequestParam(required=false) Long goalId){
        var today=LocalDate.now(LedgerService.ZONE);
        if(date==null || date.getYear()<2000 || date.isAfter(today)) throw Checks.bad("조회 날짜를 확인하세요.");
        var start=date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        var end=start.plusDays(6).isAfter(today)?today:start.plusDays(6);
        var week=new Totals(); var prev=new Totals();
        for(var e:ledger.all(user.id())){
            var day=e.occurredAt.atZone(LedgerService.ZONE).toLocalDate();
            if(!day.isBefore(start)&&!day.isAfter(end)) week.add(e);
            if(!day.isBefore(start.minusWeeks(1))&&!day.isAfter(end.minusWeeks(1))) prev.add(e);
        }
        var net=week.income.subtract(week.expense);
        var review=List.of("CAFE","LEISURE","SHOPPING").stream()
            .filter(c->week.categories.getOrDefault(c,ZERO).signum()>0)
            .sorted(Comparator.comparing(week.categories::get).reversed()).toList();
        int repeats=(int)week.merchants.values().stream().filter(v->v>=2).count();
        var goal=goalId==null?null:goals.findByIdAndOwnerId(goalId,user.id()).orElseThrow(Checks::missing);
        var plan=goal==null || week.count==0?null:project(goal,today,week.income,week.expense);
        String advice=week.count==0?"거래내역서를 먼저 확인하고 저장하세요.":
            plan==null?"자산 목표를 선택하면 다음 주 소비 한도를 계산해요.":
            plan.shortfall()==null?plan.status()+" · 목표 날짜와 현재 자산을 확인하세요.":
            plan.shortfall().signum()>0?"목표 속도에 못 미쳤어요. 반복 결제와 선택 지출부터 점검하세요.":
            "이번 주 저축 속도를 유지하고 다음 주 한도 안에서 소비하세요.";
        return new Report(start,end,week.count,week.income,week.expense,net,week.categories,
            prev.count==0?null:prev.expense,prev.count==0?null:week.expense.subtract(prev.expense),
            repeats,review,plan,advice);
    }

    @PostMapping("/coach")
    public Map<String,String> coach(@AuthenticationPrincipal UserPrincipal user,@RequestBody Question q){
        if(!q.consent() || q.date()==null) throw Checks.bad("조회 날짜와 코칭 동의를 확인하세요.");
        var r=report(user,q.date(),q.goalId());
        if(r.records()>0 && r.plan()!=null && r.plan().shortfall()!=null){
            var answer=ai.weekly(r);
            if(answer.isPresent())return Map.of("mode","LOCAL_AI","text",answer.get());
        }
        return Map.of("mode","RULE_BASED","text",r.advice());
    }
}
