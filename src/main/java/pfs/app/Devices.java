package pfs.app;
public interface Devices extends org.springframework.data.jpa.repository.JpaRepository<Models.Device,Long> { java.util.Optional<Models.Device> findByTokenHashAndRevokedFalse(String hash); java.util.List<Models.Device> findByOwnerIdOrderByIdDesc(Long ownerId); java.util.Optional<Models.Device> findByIdAndOwnerId(Long id, Long ownerId); }
