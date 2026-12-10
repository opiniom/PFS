package pfs.mobile;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class PaymentParserTests {
 @Test void parsesOnlyExplicitSyntheticFormat(){var p=PaymentParser.parse("PFS TEST|5000| TEST SHOP ").orElseThrow();assertEquals(5000,p.amount());assertEquals("TEST SHOP",p.merchant());}
 @Test void ignoresRealOrAmbiguousNotifications(){for(String s:new String[]{"카드 승인 5,000원", "PFS TEST|-1|SHOP","PFS TEST|0|SHOP","PFS TEST|1.5|SHOP","PFS TEST|5000| ","PFS TEST|5000|SHOP|OTHER","PFS TEST|1000000000000|SHOP"})assertTrue(PaymentParser.parse(s).isEmpty(),s);assertTrue(PaymentParser.parse(null).isEmpty());}
}
