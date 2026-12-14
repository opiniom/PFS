package pfs.app;

import java.math.BigDecimal;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;

/** paidAt is a compatibility name for shortcut capture time, never proof of payment time. */
public record IngestionRequest(BigDecimal amount, String merchant, String source,
        String capturedAt, String paidAt, String eventId, String kind, String category,
        Instant occurredAt, String note) {
    public Instant captureTime() {
        Instant canonical=parse("capturedAt",capturedAt), legacy=parse("paidAt",paidAt);
        if(canonical!=null && legacy!=null && !canonical.equals(legacy))
            throw Checks.bad("capturedAt과 paidAt은 같은 시각이어야 합니다.");
        Instant time=canonical!=null?canonical:legacy;
        if(time==null && eventId==null)
            throw Checks.bad("수집 시각 capturedAt(또는 paidAt)이 필요합니다.");
        if(time!=null && (time.isBefore(Instant.parse("2000-01-01T00:00:00Z"))
                || time.isAfter(Instant.now().plus(1,ChronoUnit.DAYS))))
            throw Checks.bad("수집 시각은 2000년 이후, 현재보다 24시간 이내의 미래여야 합니다.");
        return time;
    }
    private static Instant parse(String field,String value) {
        if(value==null)return null;
        try {
            return OffsetDateTime.parse(value, DateTimeFormatter.ISO_OFFSET_DATE_TIME)
                .toInstant().truncatedTo(ChronoUnit.MICROS);
        } catch(DateTimeParseException ex) {
            int index=ex.getErrorIndex();
            String character=index>=0 && index<value.length()
                ? String.format(java.util.Locale.ROOT,"U+%04X",value.codePointAt(index)) : "END";
            throw Checks.bad(field+" 날짜 형식 오류 [길이="+value.length()+", 위치="+index+", 문자="+character+"] 시간대 포함 ISO 8601이 필요합니다. 예: 2026-12-10T14:24:15+09:00");
        }
    }
}
