package pfs.app;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

class IngestionDateTests {
    private IngestionRequest request(String captured,String paid) {
        return new IngestionRequest(null,null,null,captured,paid,null,null,null,null,null);
    }
    @Test void exactShortcutTextIsAccepted() {
        assertEquals(Instant.parse("2026-12-12T04:56:00Z"),request("2026-12-12T13:56:00+09:00",null).captureTime());
    }
    @Test void invisibleTrailingCharacterIsDiagnosedWithoutEchoingInput() {
        String value="2026-12-12T13:56:00+09:00\u200b";
        var error=assertThrows(ResponseStatusException.class,()->request(value,null).captureTime());
        assertTrue(error.getReason().contains("capturedAt"));
        assertTrue(error.getReason().contains("위치=25"));
        assertTrue(error.getReason().contains("U+200B"));
        assertFalse(error.getReason().contains(value));
    }
    @Test void invalidCompatibilityFieldIsIdentifiedEvenWithValidCapturedAt() {
        var error=assertThrows(ResponseStatusException.class,()->request("2026-12-12T13:56:00+09:00","private-input").captureTime());
        assertTrue(error.getReason().startsWith("paidAt 날짜 형식 오류"));
        assertFalse(error.getReason().contains("private-input"));
    }
    @Test void emptyInputHasSafeEndMarker() {
        var error=assertThrows(ResponseStatusException.class,()->request("",null).captureTime());
        assertTrue(error.getReason().contains("길이=0"));
        assertTrue(error.getReason().contains("문자=END"));
    }
}
