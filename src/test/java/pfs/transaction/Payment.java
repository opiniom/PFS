package pfs.transaction;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "payments", uniqueConstraints = @UniqueConstraint(
        name = "uk_payments_source_event", columnNames = {"source", "event_id"}))
public class Payment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, precision = 12, scale = 0)
    private BigDecimal amount;

    @Column(nullable = false, length = 200)
    private String merchant;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private TransactionController.Source source;

    @Column(name = "event_id", length = 128, updatable = false)
    private String eventId;

    @Column(nullable = false, updatable = false)
    private Instant receivedAt;

    protected Payment() {}

    Payment(BigDecimal amount, String merchant, TransactionController.Source source) {
        this(amount, merchant, source, null);
    }

    Payment(BigDecimal amount, String merchant, TransactionController.Source source, String eventId) {
        this.amount = amount;
        this.merchant = merchant;
        this.source = source;
        this.eventId = eventId;
        this.receivedAt = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
    }

    public Long getId() { return id; }
    public BigDecimal getAmount() { return amount; }
    public String getMerchant() { return merchant; }
    public TransactionController.Source getSource() { return source; }
    public Instant getReceivedAt() { return receivedAt; }
    public String getEventId() { return eventId; }
}
