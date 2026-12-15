package pfs.app;

import java.math.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class PlanningController {
    private final LedgerService ledger;private final Budgets budgets;private final Goals goals;private final Recurrings recurring;
    public PlanningController(LedgerService ledger,Budgets budgets,Goals goals,Recurrings recurring){this.ledger=ledger;this.budgets=budgets;this.goals=goals;this.recurring=recurring;}
    public record Summary(String month,BigDecimal income,BigDecimal expense,BigDecimal balance,BigDecimal budget,BigDecimal remainingBudget,Map<String,BigDecimal> categories,long unsettled,long overdue){}
    @GetMapping("/summary") public Summary summary(@AuthenticationPrincipal UserPrincipal user,@RequestParam(required=false) String month){return summarize(user.id(),LedgerService.month(month));}
    public Summary summarize(Long owner,YearMonth month){
        BigDecimal income=BigDecimal.ZERO,expense=BigDecimal.ZERO;Map<String,BigDecimal> categories=new TreeMap<>();
        for(var e:ledger.monthEntries(owner,month)){
            if(e.kind.equals("INCOME") || e.kind.equals("REMIT_IN"))income=income.add(e.amount);
            if(e.kind.equals("EXPENSE") || e.kind.equals("REMIT_OUT") || e.kind.equals("REFUND")){BigDecimal delta=e.kind.equals("REFUND")?e.amount.negate():e.amount;expense=expense.add(delta);categories.merge(e.category,delta,BigDecimal::add);}
        }
        BigDecimal budget=budgets.findByOwnerIdAndMonthKey(owner,month.toString()).map(b->b.amount).orElse(null);
        var pending=ledger.all(owner).stream().filter(e->!e.settled).toList();
        long overdue=pending.stream().filter(e->e.occurredAt.atZone(LedgerService.ZONE).toLocalDate().isBefore(LocalDate.now(LedgerService.ZONE))).count();
        return new Summary(month.toString(),income,expense,income.subtract(expense),budget,budget==null?null:budget.subtract(expense),categories,pending.size(),overdue);
    }
    public record BudgetRequest(BigDecimal amount){}
    @PutMapping("/budgets/{month}") public Map<String,Object> budget(@AuthenticationPrincipal UserPrincipal user,@PathVariable String month,@RequestBody BudgetRequest request){
        String key=LedgerService.month(month).toString();var b=budgets.findByOwnerIdAndMonthKey(user.id(),key).orElseGet(Models.Budget::new);b.ownerId=user.id();b.monthKey=key;b.amount=Checks.money(request.amount(),true);budgets.saveAndFlush(b);return Map.of("month",key,"amount",b.amount);
    }
    public record GoalRequest(String title,BigDecimal targetAmount,BigDecimal savedAmount,LocalDate targetDate){}
    public record GoalView(Long id,String title,BigDecimal targetAmount,BigDecimal savedAmount,LocalDate targetDate,BigDecimal remaining,int savingMonths,BigDecimal monthlyRequired,boolean completed){}
    private GoalView view(Models.Goal g){
        BigDecimal left=g.targetAmount.subtract(g.savedAmount).max(BigDecimal.ZERO);
        int months=(int)Math.max(1,ChronoUnit.MONTHS.between(YearMonth.now(LedgerService.ZONE),YearMonth.from(g.targetDate))+1);
        return new GoalView(g.id,g.title,g.targetAmount,g.savedAmount,g.targetDate,left,months,left.divide(BigDecimal.valueOf(months),0,RoundingMode.CEILING),left.signum()==0);
    }
    private Models.Goal fill(Models.Goal g,GoalRequest request){
        g.title=Checks.text(request.title(),100,"목표 이름");g.targetAmount=Checks.money(request.targetAmount(),false);g.savedAmount=Checks.money(request.savedAmount(),true);
        if(request.targetDate()==null || request.targetDate().isBefore(LocalDate.now(LedgerService.ZONE)) || request.targetDate().isAfter(LocalDate.now(LedgerService.ZONE).plusYears(50)))throw Checks.bad("목표 날짜를 확인해주세요.");
        g.targetDate=request.targetDate();return g;
    }
    @GetMapping("/goals") public List<GoalView> goals(@AuthenticationPrincipal UserPrincipal user){return goals.findByOwnerIdOrderByIdDesc(user.id()).stream().map(this::view).toList();}
    @PostMapping("/goals") public GoalView createGoal(@AuthenticationPrincipal UserPrincipal user,@RequestBody GoalRequest request){var g=fill(new Models.Goal(),request);g.ownerId=user.id();return view(goals.saveAndFlush(g));}
    @PutMapping("/goals/{id}") public GoalView updateGoal(@AuthenticationPrincipal UserPrincipal user,@PathVariable Long id,@RequestBody GoalRequest request){return view(goals.saveAndFlush(fill(goals.findByIdAndOwnerId(id,user.id()).orElseThrow(Checks::missing),request)));}
    @DeleteMapping("/goals/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void deleteGoal(@AuthenticationPrincipal UserPrincipal user,@PathVariable Long id){goals.delete(goals.findByIdAndOwnerId(id,user.id()).orElseThrow(Checks::missing));}
    public record RecurringRequest(String merchant,BigDecimal amount,String kind,String category,int dayOfMonth,LocalDate startsOn){}
    public record RecurringView(Long id,String merchant,BigDecimal amount,String kind,String category,int dayOfMonth,LocalDate startsOn){}
    @GetMapping("/recurring") public List<RecurringView> recurring(@AuthenticationPrincipal UserPrincipal user){return recurring.findByOwnerIdAndActiveTrue(user.id()).stream().map(r->new RecurringView(r.id,r.merchant,r.amount,r.kind,r.category,r.dayOfMonth,r.startsOn)).toList();}
    @PostMapping("/recurring") public RecurringView addRecurring(@AuthenticationPrincipal UserPrincipal user,@RequestBody RecurringRequest request){
        if(request.dayOfMonth()<1 || request.dayOfMonth()>31 || request.startsOn()==null || request.startsOn().isBefore(LocalDate.of(2000,1,1)))throw Checks.bad("반복 날짜를 확인해주세요.");
        var r=new Models.Recurring();r.ownerId=user.id();r.merchant=Checks.text(request.merchant(),200,"내역 이름");r.amount=Checks.money(request.amount(),false);r.kind=Checks.kind(request.kind());r.category=Checks.category(request.category());r.dayOfMonth=request.dayOfMonth();r.startsOn=request.startsOn();r=recurring.saveAndFlush(r);
        return new RecurringView(r.id,r.merchant,r.amount,r.kind,r.category,r.dayOfMonth,r.startsOn);
    }
    @DeleteMapping("/recurring/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void stopRecurring(@AuthenticationPrincipal UserPrincipal user,@PathVariable Long id){var r=recurring.findByIdAndOwnerId(id,user.id()).orElseThrow(Checks::missing);r.active=false;recurring.saveAndFlush(r);}
    @PostMapping("/recurring/apply") public Map<String,Integer> applyRecurring(@AuthenticationPrincipal UserPrincipal user,@RequestParam(required=false) String month){
        var target=LedgerService.month(month);var current=YearMonth.now(LedgerService.ZONE);
        if(target.isAfter(current) || target.isBefore(current.minusMonths(12)))throw Checks.bad("고정 내역은 최근 12개월과 이번 달에만 반영할 수 있습니다.");
        int added=0;
        for(var r:recurring.findByOwnerIdAndActiveTrue(user.id())){
            var date=target.atDay(Math.min(r.dayOfMonth,target.lengthOfMonth()));
            if(date.isBefore(r.startsOn)||date.isAfter(LocalDate.now(LedgerService.ZONE)))continue;
            var command=new LedgerService.Command(r.amount,r.merchant,"RECURRING","rule-"+r.id+"-"+target,r.kind,r.category,date.atTime(12,0).atZone(LedgerService.ZONE).toInstant(),null);
            if(!ledger.create(user.id(),"recurring",command).duplicate())added++;
        }
        return Map.of("added",added);
    }
    @GetMapping("/coaching") public Map<String,Object> coaching(@AuthenticationPrincipal UserPrincipal user,@RequestParam(required=false) String month){
        var s=summarize(user.id(),LedgerService.month(month));var messages=new ArrayList<String>();
        messages.add("이번 달 순지출은 "+s.expense().toPlainString()+"원, 수입에서 순지출을 뺀 금액은 "+s.balance().toPlainString()+"원입니다.");
        if(s.remainingBudget()!=null)messages.add(s.remainingBudget().signum()<0?"예산을 "+s.remainingBudget().abs().toPlainString()+"원 초과했습니다. 남은 지출 계획을 확인해주세요.":"예산에서 "+s.remainingBudget().toPlainString()+"원이 남았습니다.");
        if(s.overdue()>0)messages.add("이전 날짜의 미정산 내역 "+s.overdue()+"건이 남아 있습니다.");
        for(var g:goals.findByOwnerIdOrderByIdDesc(user.id())){var v=view(g);messages.add(v.title()+": 목표까지 "+v.remaining().toPlainString()+"원, 이번 달부터 월 "+v.monthlyRequired().toPlainString()+"원씩 준비하는 계획입니다.");}
        return Map.of("mode","RULE_BASED","messages",messages,"explanation","실제 기록과 정해진 계산식으로 만든 요약입니다. 외부 AI에는 전송하지 않았습니다.");
    }
}
