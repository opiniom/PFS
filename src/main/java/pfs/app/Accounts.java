package pfs.app;
public interface Accounts extends org.springframework.data.jpa.repository.JpaRepository<Models.Account,Long> {
    java.util.Optional<Models.Account> findByEmail(String email);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select a from #{#entityName} a where a.id = :id")
    java.util.Optional<Models.Account> lockForIngestion(@org.springframework.data.repository.query.Param("id") Long id);
}
