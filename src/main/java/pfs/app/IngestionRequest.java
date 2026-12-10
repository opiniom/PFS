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
        Instant canonical=parse(capturedAt), legacy=parse(paidAt);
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
    private static Instant parse(String value) {
        if(value==null)return null;
        try {
            return OffsetDateTime.parse(value, DateTimeFormatter.ISO_OFFSET_DATE_TIME)
                .toInstant().truncatedTo(ChronoUnit.MICROS);
        } catch(DateTimeParseException ex) {
            throw Checks.bad("수집 시각은 시간대가 포함된 ISO 8601 형식이어야 합니다. 예: 2026-12-10T14:24:15+09:00");
        }
    }
}
