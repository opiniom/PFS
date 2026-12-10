package pfs.app;
public interface Goals extends org.springframework.data.jpa.repository.JpaRepository<Models.Goal,Long> { java.util.List<Models.Goal> findByOwnerIdOrderByIdDesc(Long ownerId); java.util.Optional<Models.Goal> findByIdAndOwnerId(Long id, Long ownerId); }
