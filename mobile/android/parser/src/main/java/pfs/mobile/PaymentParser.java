package pfs.mobile;
import java.util.Optional;
import java.util.regex.Pattern;
/** Strict synthetic format only; never guess real bank notification fields. */
public final class PaymentParser {
    private static final Pattern SAMPLE=Pattern.compile("^PFS TEST\\|([1-9][0-9]{0,11})\\|([^|\\r\\n]{1,200})$");
    public record Payment(long amount,String merchant){}
    public static Optional<Payment> parse(String text){
        if(text==null)return Optional.empty();var m=SAMPLE.matcher(text);if(!m.matches()||m.group(2).trim().isEmpty())return Optional.empty();return Optional.of(new Payment(Long.parseLong(m.group(1)),m.group(2).trim()));
    }
}
