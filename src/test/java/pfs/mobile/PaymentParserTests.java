package pfs.mobile;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PaymentParserTests {

    @Test
    void parsesOnlyExplicitSyntheticFormat() {
        var p = PaymentParser.parse("PFS TEST|5000| TEST SHOP ").orElseThrow();
        assertEquals(5000, p.amount());
        assertEquals("TEST SHOP", p.merchant());
        assertEquals("EXPENSE", p.kind());
    }

    @Test
    void ignoresRealOrAmbiguousNotificationsInLegacyParse() {
        for (String s : new String[]{
                "카드 승인 5,000원",
                "PFS TEST|-1|SHOP",
                "PFS TEST|0|SHOP",
                "PFS TEST|1.5|SHOP",
                "PFS TEST|5000| ",
                "PFS TEST|5000|SHOP|OTHER",
                "PFS TEST|1000000000000|SHOP"
        }) {
            assertTrue(PaymentParser.parse(s).isEmpty(), s);
        }
        assertTrue(PaymentParser.parse(null).isEmpty());
    }

    @Test
    void parsesSamsungPayNotifications() {
        var p1 = PaymentParser.parseNotification(
                PaymentParser.PKG_SAMSUNG_PAY,
                "삼성페이 결제 완료",
                "스타벅스 4,500원 결제"
        ).orElseThrow();
        assertEquals(4500, p1.amount());
        assertEquals("스타벅스", p1.merchant());
        assertEquals("EXPENSE", p1.kind());
        assertEquals("SAMSUNG_PAY", p1.provider());

        var p2 = PaymentParser.parseNotification(
                PaymentParser.PKG_SAMSUNG_PAY,
                "신한카드",
                "CU 편의점 3,200원 일시불"
        ).orElseThrow();
        assertEquals(3200, p2.amount());
        assertEquals("CU 편의점", p2.merchant());
        assertEquals("EXPENSE", p2.kind());

        var p3 = PaymentParser.parseNotification(
                PaymentParser.PKG_SAMSUNG_PAY,
                "Samsung Wallet",
                "올리브영 15,000원 결제 취소"
        ).orElseThrow();
        assertEquals(15000, p3.amount());
        assertEquals("올리브영", p3.merchant());
        assertEquals("REFUND", p3.kind());
    }

    @Test
    void parsesTossNotifications() {
        var p1 = PaymentParser.parseNotification(
                PaymentParser.PKG_TOSS,
                "토스페이 결제",
                "스타벅스에서 4,500원 결제했어요."
        ).orElseThrow();
        assertEquals(4500, p1.amount());
        assertEquals("스타벅스", p1.merchant());
        assertEquals("EXPENSE", p1.kind());
        assertEquals("TOSS", p1.provider());

        var p2 = PaymentParser.parseNotification(
                PaymentParser.PKG_TOSS,
                "결제 취소",
                "배달의민족에서 18,000원 환불됐어요."
        ).orElseThrow();
        assertEquals(18000, p2.amount());
        assertEquals("배달의민족", p2.merchant());
        assertEquals("REFUND", p2.kind());

        var p3 = PaymentParser.parseNotification(
                PaymentParser.PKG_TOSS,
                "송금 완료",
                "홍길동님께 10,000원 보냈어요."
        ).orElseThrow();
        assertEquals(10000, p3.amount());
        assertEquals("홍길동", p3.merchant());
        assertEquals("TRANSFER", p3.kind());

        var p4 = PaymentParser.parseNotification(
                PaymentParser.PKG_TOSS,
                "입금 알림",
                "김철수님이 25,000원 보냈어요."
        ).orElseThrow();
        assertEquals(25000, p4.amount());
        assertEquals("김철수", p4.merchant());
        assertEquals("INCOME", p4.kind());
    }

    @Test
    void parsesKakaoPayAppAndAlimtalkOnly() {
        var p1 = PaymentParser.parseNotification(
                PaymentParser.PKG_KAKAO_PAY,
                "카카오페이 결제",
                "결제 완료\n가맹점: 메가커피\n결제금액: 2,000원"
        ).orElseThrow();
        assertEquals(2000, p1.amount());
        assertEquals("메가커피", p1.merchant());
        assertEquals("EXPENSE", p1.kind());
        assertEquals("KAKAO_PAY", p1.provider());

        var p2 = PaymentParser.parseNotification(
                PaymentParser.PKG_KAKAO_TALK,
                "카카오페이",
                "4,500원 결제 완료 (이디야커피)"
        ).orElseThrow();
        assertEquals(4500, p2.amount());
        assertEquals("이디야커피", p2.merchant());
        assertEquals("EXPENSE", p2.kind());
        assertEquals("KAKAO_PAY", p2.provider());

        // Normal KakaoTalk chat message mentioning money must be ignored
        assertTrue(PaymentParser.parseNotification(
                PaymentParser.PKG_KAKAO_TALK,
                "홍길동",
                "아까 스타벅스에서 4,500원 결제했어"
        ).isEmpty());
    }

    @Test
    void parsesNaverPayNotificationsAndUsesBigText() {
        var p1 = PaymentParser.parseNotification(
                PaymentParser.PKG_NAVER_PAY,
                "네이버페이",
                "결제 완료",
                "결제 완료\n결제처: 무신사\n결제금액: 49,000원"
        ).orElseThrow();
        assertEquals(49000, p1.amount());
        assertEquals("무신사", p1.merchant());
        assertEquals("EXPENSE", p1.kind());
        assertEquals("NAVER_PAY", p1.provider());

        var p2 = PaymentParser.parseNotification(
                PaymentParser.PKG_NAVER_PAY,
                "네이버페이 결제",
                "[네이버페이] 쿠팡 12,900원 결제 취소"
        ).orElseThrow();
        assertEquals(12900, p2.amount());
        assertEquals("쿠팡", p2.merchant());
        assertEquals("REFUND", p2.kind());

        // Normal Naver app notification without Naver Pay context must be ignored
        assertTrue(PaymentParser.parseNotification(
                PaymentParser.PKG_NAVER_APP,
                "네이버 뉴스",
                "커피 5,000원 결제 시대"
        ).isEmpty());
    }

    @Test
    void ignoresPromotionalAndNonPaymentNotifications() {
        assertTrue(PaymentParser.parseNotification(
                PaymentParser.PKG_TOSS,
                "토스 만보기",
                "오늘 10,000원 혜택 이벤트 참여하세요"
        ).isEmpty());

        assertTrue(PaymentParser.parseNotification(
                PaymentParser.PKG_SAMSUNG_PAY,
                "삼성페이 이벤트",
                "쿠폰 5,000원 결제 시 할인 혜택"
        ).isEmpty());

        assertTrue(PaymentParser.parseNotification(
                PaymentParser.PKG_NAVER_PAY,
                "네이버페이",
                "리뷰 작성하고 1,000원 포인트 적립 받으세요"
        ).isEmpty());

        assertTrue(PaymentParser.parseNotification(
                "com.unknown.app",
                "결제 완료",
                "스타벅스 4,500원 결제"
        ).isEmpty());
    }
}
