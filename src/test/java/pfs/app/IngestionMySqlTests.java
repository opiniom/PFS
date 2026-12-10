package pfs.app;

import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@EnabledIfEnvironmentVariable(named="PFS_INGEST_MYSQL_TEST",matches="true")
class IngestionMySqlTests extends IngestionContract {
    @DynamicPropertySource static void mysql(DynamicPropertyRegistry registry){
        String url=System.getenv("PFS_INGEST_MYSQL_URL");
        if(url==null || !url.matches("jdbc:mysql://127\\.0\\.0\\.1:3306/pfs_ingest_test_[a-zA-Z0-9_]+\\?.*"))
            throw new IllegalArgumentException("Use an isolated pfs_ingest_test_* database");
        registry.add("spring.datasource.url",()->url);
        registry.add("spring.datasource.username",()->System.getenv("PFS_INGEST_MYSQL_USER"));
        registry.add("spring.datasource.password",()->System.getenv().getOrDefault("PFS_INGEST_MYSQL_PASSWORD",""));
        registry.add("spring.jpa.properties.hibernate.jdbc.time_zone",()->"UTC");
        registry.add("spring.flyway.baseline-on-migrate",()->"false");
    }
}
