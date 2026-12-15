package pfs.app;

import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.*;

@SpringBootTest(properties="pfs.ai.enabled=false")
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named="PFS_MYSQL_TEST",matches="true")
class StatementMySqlTests extends StatementTests {
    @DynamicPropertySource static void database(DynamicPropertyRegistry registry){
        registry.add("spring.datasource.url",()->"jdbc:mysql://127.0.0.1:3307/pfs?connectionTimeZone=UTC&allowPublicKeyRetrieval=true&useSSL=false");
        registry.add("spring.datasource.username",()->"root");registry.add("spring.datasource.password",()->System.getenv("PFS_MYSQL_PASSWORD"));
        registry.add("spring.flyway.baseline-on-migrate",()->"false");
}
}
