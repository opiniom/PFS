package pfs.transaction;

import java.math.BigDecimal;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PaymentReceiver {
    private final PaymentRepository repository;

    public PaymentReceiver(PaymentRepository repository) {
        this.repository = repository;
    }

    public record Result(Payment payment, boolean duplicate) {}

    // Repository writes own their transactions. A failed insert must roll back
    // before reading the winning concurrent request's committed payment.
    public Result receive(BigDecimal amount, String merchant, TransactionController.Source source, String eventId) {
        if (eventId != null) {
            var existing = repository.findBySourceAndEventId(source, eventId);
            if (existing.isPresent()) return replay(existing.get(), amount, merchant);
        }
        try {
            return new Result(repository.saveAndFlush(new Payment(amount, merchant, source, eventId)), false);
        } catch (DataIntegrityViolationException exception) {
            if (eventId == null) throw exception;
            var existing = repository.findBySourceAndEventId(source, eventId);
            if (existing.isEmpty()) throw exception;
            return replay(existing.get(), amount, merchant);
        }
    }

    private Result replay(Payment existing, BigDecimal amount, String merchant) {
        if (existing.getAmount().compareTo(amount) != 0 || !existing.getMerchant().equals(merchant)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "eventId already belongs to a different payment");
        }
        return new Result(existing, true);
    }
}
