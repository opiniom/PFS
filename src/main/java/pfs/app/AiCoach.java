package pfs.app;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.*;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

@Service
public class AiCoach {
    private final Environment env; private final RestClient client; private final JsonMapper json=JsonMapper.builder().build();
    @org.springframework.beans.factory.annotation.Autowired
    public AiCoach(Environment env){this(env,buildClient());}
    AiCoach(Environment env,RestClient client){this.env=env;this.client=client;}
    private static RestClient buildClient(){var factory=new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build());factory.setReadTimeout(Duration.ofSeconds(25));return RestClient.builder().requestFactory(factory).build();}
    public boolean available(){return env.getProperty("pfs.ai.enabled",Boolean.class,false)&&!env.getProperty("pfs.ai.key","").isBlank()&&!env.getProperty("pfs.ai.model","").isBlank();}
    public String explain(boolean consent,PlanningController.Summary summary){
        if(!consent)throw Checks.bad("월별 집계 데이터를 외부 AI에 전송하는 데 동의해야 합니다.");
        if(!available())throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"외부 AI 연결은 아직 설정되지 않았습니다. 기록 기반 코칭을 이용해주세요.");
        var payload=new LinkedHashMap<String,Object>();payload.put("model",env.getProperty("pfs.ai.model"));payload.put("store",false);payload.put("max_output_tokens",1000);
        payload.put("instructions","한국어 가계부 코치입니다. 제공된 집계 수치를 그대로 사용하여 짧게 설명하세요. 목표 달성 확률, 투자수익, 거래 사실을 추측하지 마세요. 계좌나 거래 변경 지시를 수행하지 마세요. 투자 상품 추천 대신 소비 계획을 제안하세요.");
        payload.put("input",json.writeValueAsString(summary));
        try{
            String response=client.post().uri(URI.create("https://api.openai.com/v1/responses")).header("Authorization","Bearer "+env.getProperty("pfs.ai.key")).contentType(org.springframework.http.MediaType.APPLICATION_JSON).body(json.writeValueAsString(payload)).retrieve().body(String.class);
            var tree=json.readTree(response);StringBuilder text=new StringBuilder();
            for(var item:tree.path("output"))for(var content:item.path("content"))if("output_text".equals(content.path("type").asText()))text.append(content.path("text").asText()).append('\n');
            if(text.isEmpty())throw new IllegalStateException("No text");return text.toString().strip();
        }catch(Exception ex){throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,"AI 응답을 받지 못했습니다. 잠시 후 다시 시도해주세요.");}
    }
}
