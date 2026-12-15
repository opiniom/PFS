package pfs.app;

import java.util.Map;
import org.springframework.dao.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
public class ApiErrors {
    @ExceptionHandler(org.springframework.web.multipart.support.MissingServletRequestPartException.class)
    ResponseEntity<Map<String,String>> missingPart(){
        return ResponseEntity.badRequest().body(Map.of("message","파일 전송이 불완전해요. 기기에 저장한 파일을 다시 선택하고 암호를 다시 입력하세요."));
    }
    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<Map<String,String>> status(ResponseStatusException e){return ResponseEntity.status(e.getStatusCode()).body(Map.of("message",e.getReason()==null?"요청을 확인해주세요.":e.getReason()));}
    @ExceptionHandler({org.springframework.http.converter.HttpMessageNotReadableException.class,org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class})
    ResponseEntity<Map<String,String>> bad(Exception e){return ResponseEntity.badRequest().body(Map.of("message","입력 형식을 확인해주세요."));}
    @ExceptionHandler({DataIntegrityViolationException.class,OptimisticLockingFailureException.class})
    ResponseEntity<Map<String,String>> conflict(Exception e){return ResponseEntity.status(409).body(Map.of("message","변경 사항이 충돌했습니다. 새로고침 후 다시 시도해주세요."));}
    @ExceptionHandler({PessimisticLockingFailureException.class,org.springframework.transaction.TransactionTimedOutException.class})
    ResponseEntity<Map<String,String>> busy(Exception e){return ResponseEntity.status(503).header("Retry-After","1").body(Map.of("message","동시 요청을 처리 중입니다. 잠시 후 다시 시도해주세요."));}
}
