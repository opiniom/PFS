package pfs.app;

import java.math.BigDecimal;
import java.time.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.*;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named="PFS_MYSQL_TEST",matches="true")
class MySqlCompatibilityTests {
    @DynamicPropertySource static void database(DynamicPropertyRegistry registry){
        registry.add("spring.datasource.url",()->"jdbc:mysql://127.0.0.1:3307/pfs?connectionTimeZone=UTC&allowPublicKeyRetrieval=true&useSSL=false");
        registry.add("spring.datasource.username",()->"root");registry.add("spring.datasource.password",()->System.getenv("PFS_MYSQL_PASSWORD"));
        registry.add("spring.flyway.baseline-on-migrate",()->"false");
    }
    @Autowired Accounts accounts; @Autowired LedgerService ledger; @Autowired JdbcTemplate jdbc;
    @Test void mysqlMigrationsPersistenceAndIdempotencyWork(){
        var a=new Models.Account();a.email=UUID.randomUUID()+"@example.test";a.displayName="MYSQL TEST";a.passwordHash="test-only";a=accounts.saveAndFlush(a);
        var request=new LedgerService.Command(new BigDecimal("5000"),"MYSQL SYNTHETIC","MANUAL","mysql-event",null,null,null,null);
        var first=ledger.create(a.id,"manual",request,false);var second=ledger.create(a.id,"manual",request,false);
        assertFalse(first.duplicate());assertTrue(second.duplicate());assertEquals(first.entry().id,second.entry().id);
        assertEquals("21:00",accounts.findById(a.id).orElseThrow().settlementTime);
        assertEquals(3,jdbc.queryForObject("select count(*) from flyway_schema_history where success=1",Integer.class));
        assertEquals("MYSQL SYNTHETIC",ledger.find(a.id,first.entry().id).merchant);
    }
}
