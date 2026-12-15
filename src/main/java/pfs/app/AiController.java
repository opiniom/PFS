package pfs.app;

import java.util.Map;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/coaching/ai")
public class AiController {
    private final AiCoach ai; private final PlanningController planning;
    public AiController(AiCoach ai,PlanningController planning){this.ai=ai;this.planning=planning;}
    @GetMapping("/status") public Map<String,Boolean> status(){return Map.of("available",ai.available());}
    public record Request(boolean consent,String month){}
    @PostMapping
    public Map<String,String> explain(@AuthenticationPrincipal UserPrincipal user, @RequestBody Request request) {
        var month = LedgerService.month(request.month());
        var answer = ai.explain(request.consent(), planning.summarize(user.id(), month));
        if (answer.isPresent()) return Map.of("mode", "LOCAL_AI", "text", answer.get());
        var rules = planning.coaching(user, month.toString());
        var messages = (List<?>) rules.get("messages");
        return Map.of("mode", "RULE_BASED", "text", "기록 기반 코칭 · " +
            String.join(" ", messages.stream().map(Object::toString).toList()));
    }
}
