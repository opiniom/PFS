package pfs.app;

import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/coaching/ai")
public class AiController {
    private final AiCoach ai; private final PlanningController planning;
    public AiController(AiCoach ai,PlanningController planning){this.ai=ai;this.planning=planning;}
    @GetMapping("/status") public Map<String,Boolean> status(){return Map.of("available",ai.available());}
    public record Request(boolean consent,String month){}
    @PostMapping public Map<String,String> explain(@AuthenticationPrincipal UserPrincipal user,@RequestBody Request request){return Map.of("mode","EXTERNAL_AI","text",ai.explain(request.consent(),planning.summarize(user.id(),LedgerService.month(request.month()))));}
}
