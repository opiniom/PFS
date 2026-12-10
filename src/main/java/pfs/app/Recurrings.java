package pfs.app;
public interface Recurrings extends org.springframework.data.jpa.repository.JpaRepository<Models.Recurring,Long> { java.util.List<Models.Recurring> findByOwnerIdAndActiveTrue(Long ownerId); java.util.Optional<Models.Recurring> findByIdAndOwnerId(Long id,Long ownerId); }
