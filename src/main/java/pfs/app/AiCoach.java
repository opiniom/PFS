package pfs.app;

import java.net.URI;
import java.net.ProxySelector;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.*;
import org.springframework.core.env.Environment;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

@Service
public class AiCoach {
    private final Environment env;
    private final RestClient client;
    private final JsonMapper json = JsonMapper.builder().build();

    @org.springframework.beans.factory.annotation.Autowired
    public AiCoach(Environment env) { this(env, buildClient()); }

    AiCoach(Environment env, RestClient client) {
        this.env = env;
        this.client = client;
    }

    private static RestClient buildClient() {
        var http = HttpClient.newBuilder().proxy(ProxySelector.of(null))
            .connectTimeout(Duration.ofSeconds(2)).build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(90));
        return RestClient.builder().requestFactory(factory).build();
    }

    private String model() { return env.getProperty("pfs.ai.model", "qwen3:14b"); }

    public boolean available() {
        return env.getProperty("pfs.ai.enabled", Boolean.class, true)
            && model().matches("qwen3:(14b|8b)");
    }

    // Keep amounts, category totals and all arithmetic on the Java side.
    private String coachingContext(PlanningController.Summary s) {
        String budget = s.remainingBudget() == null ? "미설정" :
            s.remainingBudget().signum() < 0 ? "초과" :
            s.remainingBudget().signum() == 0 ? "소진" : "여유 있음";
        String focus = s.categories().entrySet().stream()
            .filter(entry -> entry.getValue().signum() > 0)
            .max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse("NONE");
        return json.writeValueAsString(Map.of(
            "월 전체 예산 상태", budget,
            "기록된 수지", s.balance().signum() < 0 ? "지출이 수입보다 큼" : "적자 아님",
            "가장 큰 순지출 항목", focus,
            "기한 지난 미정산 있음", s.overdue() > 0));
    }

    public Optional<String> explain(boolean consent, PlanningController.Summary summary) {
        if (!consent) throw Checks.bad("로컬 AI 설명 요청에 동의해주세요.");
        if (!available()) return Optional.empty();
        try {
            var payload = Map.of("model", model(), "stream", false, "think", false,
                "options", Map.of("temperature", 0.3, "num_predict", 180, "num_ctx", 4096),
                "messages", List.of(
                    Map.of("role", "system", "content", """
                        한국어 가계부 코치입니다. 제공된 월별 상태를 바탕으로 다음 행동만 제안하세요.
                        금액, 숫자, 투자 추천, 기록에 없는 사실, 항목별 예산 판단은 금지합니다.
                        가장 큰 지출 항목에 맞는 구체적인 행동을 두 문장 안에 권하세요. 예산 미설정 시 예산을 언급하지 마세요.
                        예산 초과나 적자라면 다정하지만 단호한 잔소리도 포함하세요.
                        """),
                    Map.of("role", "user", "content", coachingContext(summary))));
            String response = client.post().uri(URI.create("http://127.0.0.1:11434/api/chat"))
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .body(json.writeValueAsString(payload)).retrieve().body(String.class);
            var tree = json.readTree(response);
            var content = tree.path("message").path("content");
            if (!tree.path("done").asBoolean() || tree.has("error") || !content.isString()
                || "length".equals(tree.path("done_reason").asString(""))) return Optional.empty();
            String text = content.asString().strip();
            if ((summary.budget() == null && text.contains("예산")) || text.matches("(?s).*[0-9].*")) return Optional.empty();
            if (text.contains("<think>") || !text.matches("(?s).*[가-힣].*")) return Optional.empty();
            return Optional.of(text);
        } catch (RuntimeException ignored) {
            return Optional.empty();
        }
    }
}
