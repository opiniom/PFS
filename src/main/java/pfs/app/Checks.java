package pfs.app;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.math.BigDecimal;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class Checks {
    private Checks() {}
    public static final Set<String> CATEGORIES=Set.of("FOOD","CAFE","TRANSPORT","SHOPPING","HOUSING","HEALTH","LEISURE","SALARY","OTHER");
    public static String text(String value,int max,String field) {
        if(value==null || value.isBlank() || value.length()>max) throw bad(field+" 값을 확인해주세요.");
        return value.strip();
    }
    public static BigDecimal money(BigDecimal value,boolean zero) {
        if(value==null || value.compareTo(BigDecimal.ZERO)<0 || (!zero && value.signum()==0)
            || value.compareTo(new BigDecimal("999999999999"))>0 || value.stripTrailingZeros().scale()>0) throw bad("금액은 허용 범위의 원 단위 정수여야 합니다.");
        return value.setScale(0);
    }
    public static String kind(String value) {
        if(value==null) return "EXPENSE";
        if(!Set.of("EXPENSE","INCOME","TRANSFER","REFUND","REMIT_IN","REMIT_OUT","SAVING","INVESTMENT","OWN_IN","OWN_OUT","SAVING_IN","INVESTMENT_IN").contains(value)) throw bad("거래 종류를 확인해주세요.");
        return value;
    }
    public static String category(String value) {
        if(value==null) return "OTHER";
        if(!CATEGORIES.contains(value)) throw bad("카테고리를 확인해주세요."); return value;
    }
    public static String hash(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch(NoSuchAlgorithmException exception) { throw new IllegalStateException(exception); }
    }
    public static ResponseStatusException bad(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST,message); }
    public static ResponseStatusException missing() { return new ResponseStatusException(HttpStatus.NOT_FOUND,"내역을 찾을 수 없습니다."); }
}
