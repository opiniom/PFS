package pfs.app;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

interface StatementParser {
    boolean accepts(String header);
    List<Row> parse(List<String> lines);

    record Row(int line, String institution, String reference, LocalDateTime time,
               BigDecimal amount, String merchant, String direction, String kind, String category) {
        private static final Set<String> IN = Set.of("INCOME","REFUND","REMIT_IN","OWN_IN","SAVING_IN","INVESTMENT_IN");
        private static final Set<String> OUT = Set.of("EXPENSE","REMIT_OUT","OWN_OUT","SAVING","INVESTMENT");

        static String alias(String value, int limit) {
            String name = Checks.text(value,limit,"별칭");
            if (name.matches("(?s).*[\\p{Cc}\\p{Cf}].*") || name.matches("^[=+@-].*")
                    || name.replaceAll("[^\\p{Nd}]","").length() >= 6)
                throw Checks.bad("계좌번호와 개인정보를 제외한 별칭을 사용하세요.");
            return name;
        }

        Row checked() {
            if (time == null || time.getYear()<2000 || time.isAfter(LocalDateTime.now(LedgerService.ZONE))
                    || time.getNano()!=0 || kind==null || category==null ||
                    !("IN".equals(direction) && IN.contains(kind) || "OUT".equals(direction) && OUT.contains(kind)))
                throw Checks.bad("거래 일시 또는 입출금과 유형을 확인하세요.");
            if (reference==null || reference.matches(".*[0-9]{6,}.*") || !reference.matches("[a-zA-Z0-9_-]{0,48}"))
                throw Checks.bad("참조값 형식을 확인하세요.");
            return new Row(line,alias(institution,40),reference,time,Checks.money(amount,false),
                alias(merchant,100),direction,kind,Checks.category(category));
        }

        String fingerprint() {
            return Checks.hash(time+":"+direction+":"+amount+":"+merchant);
        }

        String key(long owner) {
            String identity = reference.isEmpty()
                ? "row:"+fingerprint()
                : "ref:"+reference;
            return Checks.hash("statement:"+owner+":"+Checks.hash(institution)+":"+identity);
        }
    }
}
