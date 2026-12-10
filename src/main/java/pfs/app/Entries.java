package pfs.app;
public interface Entries extends org.springframework.data.jpa.repository.JpaRepository<Models.Entry,Long> {
    java.util.Optional<Models.Entry> findByIdAndOwnerIdAndDeletedFalse(Long id, Long ownerId);
    java.util.Optional<Models.Entry> findByDedupKey(String key);
    java.util.List<Models.Entry> findByOwnerIdAndDeletedFalseOrderByOccurredAtDescIdDesc(Long ownerId);
    java.util.Optional<Models.Entry> findFirstByOwnerIdAndCaptureGroupAndCapturedAtBetweenAndDeletedFalseOrderByIdAsc(
        Long ownerId, String captureGroup, java.time.Instant from, java.time.Instant to);
}
