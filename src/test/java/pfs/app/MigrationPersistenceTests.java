package pfs.app;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.DriverManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.jdbc.core.JdbcTemplate;
import pfs.PfsApplication;
import static org.junit.jupiter.api.Assertions.*;

class MigrationPersistenceTests {
    @TempDir Path directory;
    @Test void preservesLegacyDataAndRestartsAuthenticatedLedger()throws Exception{
        String url="jdbc:h2:file:"+directory.resolve("migration").toString().replace('\\','/')+";DB_CLOSE_ON_EXIT=FALSE";
        try(var connection=DriverManager.getConnection(url,"sa","");var statement=connection.createStatement()){
            statement.execute("create table payments(id bigint primary key, merchant varchar(200))");statement.execute("insert into payments values(123,'LEGACY SYNTHETIC')");
        }
        Long owner,id;
        try(var app=new SpringApplicationBuilder(PfsApplication.class).profiles("local").run("--spring.main.web-application-type=none","--spring.datasource.url="+url)){
            var account=new Models.Account();account.email="persist@example.test";account.displayName="TEST";account.passwordHash="unused-test-hash";owner=app.getBean(Accounts.class).saveAndFlush(account).id;
            id=app.getBean(LedgerService.class).create(owner,"manual",new LedgerService.Command(new BigDecimal("5000"),"PERSIST TEST","MANUAL","persist-event",null,null,null,null),false).entry().id;
            assertEquals("LEGACY SYNTHETIC",app.getBean(JdbcTemplate.class).queryForObject("select merchant from payments where id=123",String.class));
        }
        try(var app=new SpringApplicationBuilder(PfsApplication.class).profiles("local").run("--spring.main.web-application-type=none","--spring.datasource.url="+url)){
            assertEquals("persist@example.test",app.getBean(Accounts.class).findById(owner).orElseThrow().email);
            assertEquals(id,app.getBean(LedgerService.class).find(owner,id).id);
            var retry=app.getBean(LedgerService.class).create(owner,"manual",new LedgerService.Command(new BigDecimal("5000"),"PERSIST TEST","MANUAL","persist-event",null,null,null,null),false);
            assertTrue(retry.duplicate());assertEquals(id,retry.entry().id);
            assertEquals(1,app.getBean(JdbcTemplate.class).queryForObject("select count(*) from payments",Integer.class));
            assertEquals(1,app.getBean(JdbcTemplate.class).queryForObject("select count(*) from ledger_entries",Integer.class));
        }
    }
}
