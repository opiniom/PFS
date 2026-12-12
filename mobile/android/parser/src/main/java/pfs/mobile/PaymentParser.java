package pfs.mobile;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses payment notifications from supported Korean payment apps
 * (Samsung Pay, Toss, KakaoPay, Naver Pay) as well as the explicit synthetic test format.
 */
public final class PaymentParser {

    public static final String PKG_TEST = "pfs.mobile";
    public static final String PKG_SAMSUNG_PAY = "com.samsung.android.spay";
    public static final String PKG_TOSS = "viva.republica.toss";
    public static final String PKG_KAKAO_PAY = "com.kakaopay.app";
    public static final String PKG_KAKAO_TALK = "com.kakao.talk";
    public static final String PKG_NAVER_PAY = "com.naverfin.payapp";
    public static final String PKG_NAVER_APP = "com.nhn.android.search";

    public static final Set<String> DEFAULT_PACKAGES = Set.of(
            PKG_SAMSUNG_PAY,
            PKG_TOSS,
            PKG_KAKAO_PAY,
            PKG_KAKAO_TALK,
            PKG_NAVER_PAY,
            PKG_TEST
    );

    private static final long MAX_AMOUNT = 999_999_999_999L;

    private static final Pattern SAMPLE =
            Pattern.compile("^PFS TEST\\|([1-9][0-9]{0,11})\\|([^|\\r\\n]{1,200})$");

    private static final Pattern AMOUNT_WON =
            Pattern.compile("(?<![0-9\\-])([1-9][0-9]{0,2}(?:,[0-9]{3})+|[1-9][0-9]{0,11})\\s*원");

    private static final Pattern LABELED_MERCHANT =
            Pattern.compile("(?:가맹점|결제처|사용처|이용가맹점|상호|거래처)\\s*[:：]\\s*([^\\r\\n]{1,120})");

    private static final Pattern FROM_MERCHANT =
            Pattern.compile("([^\\r\\n\\[\\]()]{1,80}?)에서\\s+(?:[1-9][0-9,]{0,14})\\s*원");

    private static final Pattern PERSON_TRANSFER_OUT =
            Pattern.compile("([^\\r\\n\\[\\]()]{1,60}?)님(?:께|에게)\\s+(?:[1-9][0-9,]{0,14})\\s*원");

    private static final Pattern PERSON_TRANSFER_IN =
            Pattern.compile("([^\\r\\n\\[\\]()]{1,60}?)님이\\s+(?:[1-9][0-9,]{0,14})\\s*원");

    private static final Pattern PAREN_MERCHANT =
            Pattern.compile("(?:[1-9][0-9,]{0,14})\\s*원[^\\r\\n()]*\\(([^()\\r\\n]{1,80})\\)");

    private static final Pattern DOT_AFTER_AMOUNT =
            Pattern.compile("(?:[1-9][0-9,]{0,14})\\s*원[^\\r\\n·/|]*[·/|]\\s*([^\\r\\n]{1,80})");

    private static final Pattern DATE_TIME_NOISE =
            Pattern.compile("\\b\\d{2,4}[./-]\\d{1,2}(?:[./-]\\d{1,2})?\\b|\\b\\d{1,2}:\\d{2}(?::\\d{2})?\\b");

    private static final Pattern BRACKET_TAG =
            Pattern.compile("\\[(?:Web발신|삼성페이|삼성월렛|Samsung Pay|Samsung Wallet|토스|토스페이|카카오페이|네이버페이|승인|결제|취소|환불|체크|신용)\\]", Pattern.CASE_INSENSITIVE);

    private static final List<String> NOISE_KEYWORDS = List.of(
            "광고", "(광고)", "이벤트", "혜택", "쿠폰", "프로모션", "인증번호", "otp",
            "만보기", "행운복권", "퀴즈", "출석", "배송", "리뷰 작성", "적립 예정",
            "결제 예정", "청구서", "청구 예정", "카드 등록", "등록 완료", "업데이트",
            "시세", "추천 상품", "포인트 적립"
    );

    private static final List<String> REFUND_KEYWORDS = List.of(
            "결제 취소", "결제취소", "승인 취소", "승인취소", "취소 완료", "취소완료",
            "취소했어요", "취소되었", "취소됐", "환불 완료", "환불완료", "환불됐", "환불되었", "환불"
    );

    private static final List<String> TRANSFER_OUT_KEYWORDS = List.of(
            "송금 완료", "송금완료", "송금했어요", "송금했습니다", "보냈어요", "보냈습니다", "이체 완료", "이체완료"
    );

    private static final List<String> INCOME_KEYWORDS = List.of(
            "입금 완료", "입금완료", "입금됐", "입금되었", "받았어요", "받았습니다", "님이 "
    );

    private static final List<String> EXPENSE_KEYWORDS = List.of(
            "결제", "승인", "일시불", "할부", "출금", "사용"
    );

    private static final Pattern BOILERPLATE_WORDS = Pattern.compile(
            "(?:삼성페이|삼성월렛|Samsung\\s*Pay|Samsung\\s*Wallet|토스페이|토스뱅크\\s*체크카드|토스뱅크카드|토스뱅크|토스|"
                    + "카카오페이\\s*머니|카카오페이\\s*카드|카카오페이|네이버페이\\s*포인트|네이버페이\\s*머니|네이버페이|"
                    + "체크카드|신용카드|법인카드|일시불|\\d+개월\\s*할부|할부|"
                    + "결제\\s*취소(?:했어요|했습니다|되었습니다|됐어요)?|승인\\s*취소(?:했어요|했습니다|되었습니다|됐어요)?|"
                    + "결제\\s*완료(?:되었습니다|됐어요)?|결제(?:했어요|했습니다|되었습니다|됐어요)?|"
                    + "승인\\s*완료|승인(?:되었습니다|됐어요)?|환불\\s*완료|환불(?:됐어요|되었습니다|했어요)?|"
                    + "송금\\s*완료|송금(?:했어요|했습니다)?|보냈어요|보냈습니다|이체\\s*완료|입금\\s*완료|입금|"
                    + "출금|사용|완료|알림|내역|포인트|머니|카드|결제금액|승인금액|금액)\\s*",
            Pattern.CASE_INSENSITIVE
    );

    public record Payment(long amount, String merchant, String kind, String provider) {
        public Payment(long amount, String merchant) {
            this(amount, merchant, "EXPENSE", "TEST");
        }
    }

    /** Backward-compatible synthetic format parser. */
    public static Optional<Payment> parse(String text) {
        if (text == null) {
            return Optional.empty();
        }
        Matcher m = SAMPLE.matcher(text.trim());
        if (!m.matches() || m.group(2).trim().isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new Payment(Long.parseLong(m.group(1)), m.group(2).trim(), "EXPENSE", "TEST"));
    }

    /**
     * Parses a real Android notification from a supported package.
     * Supports synthetic test format regardless of package, and structured Korean
     * payment notifications for Samsung Pay, Toss, KakaoPay, and Naver Pay.
     */
    public static Optional<Payment> parseNotification(String packageName, String title, String text) {
        return parseNotification(packageName, title, text, null);
    }

    public static Optional<Payment> parseNotification(String packageName, String title, String text, String bigText) {
        String safeTitle = normalize(title);
        String safeText = normalize(text);
        String safeBigText = normalize(bigText);

        // 1. Always support the explicit synthetic test format first
        for (String candidate : List.of(safeText, safeBigText, safeTitle)) {
            Optional<Payment> synthetic = parse(candidate);
            if (synthetic.isPresent()) {
                return synthetic;
            }
        }

        if (packageName == null || packageName.isBlank()) {
            return Optional.empty();
        }

        // Prefer bigText over text when bigText is longer and contains full details
        String body = safeBigText.length() >= safeText.length() && !safeBigText.isEmpty()
                ? safeBigText
                : safeText;
        String combined = safeTitle.isEmpty() ? body : (body.isEmpty() ? safeTitle : safeTitle + "\n" + body);
        if (combined.isEmpty()) {
            return Optional.empty();
        }

        String provider = resolveProvider(packageName, safeTitle, combined);
        if (provider == null) {
            return Optional.empty();
        }

        // Reject promotional / non-payment noise notifications
        String lower = combined.toLowerCase(Locale.ROOT);
        for (String noise : NOISE_KEYWORDS) {
            if (lower.contains(noise)) {
                return Optional.empty();
            }
        }

        // Determine transaction kind (must have an explicit payment/transfer action)
        String kind = detectKind(combined);
        if (kind == null) {
            return Optional.empty();
        }

        // Extract amount (must be positive integer in KRW with '원')
        Long amount = extractAmount(body);
        if (amount == null) {
            amount = extractAmount(safeTitle);
        }
        if (amount == null || amount <= 0 || amount > MAX_AMOUNT) {
            return Optional.empty();
        }

        // Extract merchant / counterparty
        String merchant = extractMerchant(safeTitle, body, kind, provider);
        if (merchant.isEmpty()) {
            return Optional.empty();
        }
        if (merchant.length() > 200) {
            merchant = merchant.substring(0, 200).trim();
        }

        return Optional.of(new Payment(amount, merchant, kind, provider));
    }

    public static String providerDisplayName(String provider) {
        if (provider == null) return "자동 수집";
        return switch (provider) {
            case "SAMSUNG_PAY" -> "삼성페이";
            case "TOSS" -> "토스";
            case "KAKAO_PAY" -> "카카오페이";
            case "NAVER_PAY" -> "네이버페이";
            case "TEST" -> "테스트";
            default -> "자동 수집";
        };
    }

    private static String resolveProvider(String packageName, String title, String combined) {
        return switch (packageName) {
            case PKG_SAMSUNG_PAY -> "SAMSUNG_PAY";
            case PKG_TOSS -> "TOSS";
            case PKG_KAKAO_PAY -> "KAKAO_PAY";
            case PKG_KAKAO_TALK -> (title.contains("카카오페이") || combined.contains("카카오페이")) ? "KAKAO_PAY" : null;
            case PKG_NAVER_PAY -> "NAVER_PAY";
            case PKG_NAVER_APP -> (title.contains("네이버페이") || combined.contains("네이버페이")) ? "NAVER_PAY" : null;
            default -> null;
        };
    }

    private static String detectKind(String combined) {
        for (String kw : REFUND_KEYWORDS) {
            if (combined.contains(kw)) {
                return "REFUND";
            }
        }
        // Check income ("홍길동님이 10,000원 보냈어요") before transfer-out ("보냈어요")
        if (PERSON_TRANSFER_IN.matcher(combined).find()) {
            return "INCOME";
        }
        for (String kw : INCOME_KEYWORDS) {
            if (!kw.equals("님이 ") && combined.contains(kw)) {
                return "INCOME";
            }
        }
        if (PERSON_TRANSFER_OUT.matcher(combined).find()) {
            return "TRANSFER";
        }
        for (String kw : TRANSFER_OUT_KEYWORDS) {
            if (combined.contains(kw)) {
                return "TRANSFER";
            }
        }
        for (String kw : EXPENSE_KEYWORDS) {
            if (combined.contains(kw)) {
                return "EXPENSE";
            }
        }
        return null;
    }

    private static Long extractAmount(String text) {
        if (text == null || text.isEmpty()) {
            return null;
        }
        Matcher m = AMOUNT_WON.matcher(text);
        if (!m.find()) {
            return null;
        }
        String digits = m.group(1).replace(",", "");
        try {
            return Long.parseLong(digits);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static String extractMerchant(String title, String body, String kind, String provider) {
        String combined = title.isEmpty() ? body : (body.isEmpty() ? title : title + "\n" + body);

        // 1. Explicit label: 가맹점: ..., 결제처: ..., 사용처: ...
        Matcher labeled = LABELED_MERCHANT.matcher(combined);
        if (labeled.find()) {
            String cleaned = cleanMerchant(labeled.group(1));
            if (!cleaned.isEmpty()) return cleaned;
        }

        // 2. Transfer / Income counterparty: "홍길동님께 10,000원 보냈어요" or "홍길동님이 10,000원 보냈어요"
        if ("INCOME".equals(kind)) {
            Matcher in = PERSON_TRANSFER_IN.matcher(combined);
            if (in.find()) {
                String cleaned = cleanMerchant(in.group(1));
                if (!cleaned.isEmpty()) return cleaned;
            }
        } else if ("TRANSFER".equals(kind)) {
            Matcher out = PERSON_TRANSFER_OUT.matcher(combined);
            if (out.find()) {
                String cleaned = cleanMerchant(out.group(1));
                if (!cleaned.isEmpty()) return cleaned;
            }
        }

        // 3. "~에서 N원" pattern: "스타벅스에서 4,500원 결제했어요"
        Matcher from = FROM_MERCHANT.matcher(body);
        if (from.find()) {
            String cleaned = cleanMerchant(from.group(1));
            if (!cleaned.isEmpty()) return cleaned;
        }

        // 4. Parenthesized merchant after amount: "4,500원 결제 완료 (스타벅스)"
        Matcher paren = PAREN_MERCHANT.matcher(body);
        if (paren.find()) {
            String cleaned = cleanMerchant(paren.group(1));
            if (!cleaned.isEmpty()) return cleaned;
        }

        // 5. Separator after amount: "5,000원 결제 · 스타벅스" or "4,500원 / 스타벅스"
        Matcher dotAfter = DOT_AFTER_AMOUNT.matcher(body);
        if (dotAfter.find()) {
            String cleaned = cleanMerchant(dotAfter.group(1));
            if (!cleaned.isEmpty()) return cleaned;
        }

        // 6. Strip amount, dates, and boilerplate keywords from body lines
        String fromBody = extractResidualMerchant(body);
        if (!fromBody.isEmpty()) {
            return fromBody;
        }

        // 7. Fallback to residual from title (some apps put merchant in title and amount in text)
        String fromTitle = extractResidualMerchant(title);
        if (!fromTitle.isEmpty()) {
            return fromTitle;
        }

        // 8. Final fallback: provider display name + 결제
        return providerDisplayName(provider) + " 결제";
    }

    private static String extractResidualMerchant(String source) {
        if (source == null || source.isEmpty()) {
            return "";
        }
        String[] lines = source.split("\\r?\\n");
        for (String line : lines) {
            String stripped = BRACKET_TAG.matcher(line).replaceAll(" ");
            stripped = AMOUNT_WON.matcher(stripped).replaceAll(" ");
            stripped = DATE_TIME_NOISE.matcher(stripped).replaceAll(" ");
            stripped = BOILERPLATE_WORDS.matcher(stripped).replaceAll(" ");
            String cleaned = cleanMerchant(stripped);
            if (!cleaned.isEmpty()) {
                return cleaned;
            }
        }
        return "";
    }

    private static String cleanMerchant(String raw) {
        if (raw == null) return "";
        String s = BRACKET_TAG.matcher(raw).replaceAll(" ");
        s = DATE_TIME_NOISE.matcher(s).replaceAll(" ");
        s = s.replaceAll("[·•|/,:：()\\[\\]]+", " ");
        s = s.replaceAll("\\s+", " ").trim();
        // Trim dangling Korean particles if any remained at the end
        if (s.endsWith("에서") && s.length() > 2) {
            s = s.substring(0, s.length() - 2).trim();
        }
        // Reject if only punctuation or pure digits
        if (s.isEmpty() || s.matches("^[0-9.,\\-+\\s]+$")) {
            return "";
        }
        return s;
    }

    private static String normalize(String value) {
        if (value == null) return "";
        return Normalizer.normalize(value, Normalizer.Form.NFKC).trim();
    }
}
