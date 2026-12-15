package pfs.transaction;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, Long> {
    java.util.Optional<Payment> findBySourceAndEventId(TransactionController.Source source, String eventId);
}
