package pfs.app;
public interface Budgets extends org.springframework.data.jpa.repository.JpaRepository<Models.Budget,Long> { java.util.Optional<Models.Budget> findByOwnerIdAndMonthKey(Long ownerId,String monthKey); }
