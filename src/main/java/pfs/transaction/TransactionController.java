package pfs.transaction;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

/** Local prototype: stores synthetic payments without forwarding them. */
@org.springframework.context.annotation.Profile("legacy-test")
@RestController
@RequestMapping("/api/transactions")
public class TransactionController {
    private final PaymentRepository repository;
    private final PaymentReceiver receiver;

    public TransactionController(PaymentRepository repository, PaymentReceiver receiver) {
        this.repository = repository;
        this.receiver = receiver;
    }

    public enum Source { APPLE_PAY, ANDROID_NOTIFICATION }

    public record PaymentRequest(BigDecimal amount, String merchant, Source source, String eventId) {}
    public record PaymentReceipt(String status, BigDecimal amount, String merchant, Source source,
                                 Long id, Instant receivedAt, boolean duplicate) {}
    public record PaymentView(Long id, BigDecimal amount, String merchant, Source source, Instant receivedAt) {
        static PaymentView from(Payment payment) {
            return new PaymentView(payment.getId(), payment.getAmount(), payment.getMerchant(),
                    payment.getSource(), payment.getReceivedAt());
        }
    }
    public record PaymentPage(List<PaymentView> items, int page, int size, long totalElements, int totalPages) {}

    @GetMapping("/{id}")
    public PaymentView find(@PathVariable("id") Long id) {
        return repository.findById(id).map(PaymentView::from)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found"));
    }

    @GetMapping
    public PaymentPage list(@RequestParam(name = "page", defaultValue = "0") int page,
                            @RequestParam(name = "size", defaultValue = "20") int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "page >= 0, size between 1 and 100 required");
        }
        var result = repository.findAll(PageRequest.of(page, size, Sort.by("id").descending()));
        return new PaymentPage(result.getContent().stream().map(PaymentView::from).toList(),
                page, size, result.getTotalElements(), result.getTotalPages());
    }

    @PostMapping
    public PaymentReceipt receive(@RequestBody PaymentRequest request) {
        if (request.amount() == null || request.amount().signum() <= 0
                || request.amount().compareTo(new BigDecimal("999999999999")) > 0
                || request.amount().stripTrailingZeros().scale() > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "amount must be a positive whole KRW amount up to 999999999999");
        }
        if (request.merchant() == null || request.merchant().isBlank()
                || request.merchant().length() > 200) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "merchant must contain 1 to 200 characters");
        }
        if (request.source() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "source is required");
        }
        if (request.eventId() != null && !request.eventId().matches("[A-Za-z0-9._:-]{1,128}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "eventId must be 1-128 ASCII letters, digits, dots, underscores, colons or hyphens");
        }
        var result = receiver.receive(request.amount(), request.merchant().strip(), request.source(), request.eventId());
        Payment payment = result.payment();
        return new PaymentReceipt("RECEIVED", payment.getAmount(), payment.getMerchant(), payment.getSource(),
                payment.getId(), payment.getReceivedAt(), result.duplicate());
    }
}
