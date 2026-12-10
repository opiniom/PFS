import java.sql.*;
import java.time.*;
import java.util.*;

/** One-shot import from an offline H2 backup into an empty migrated MySQL schema. */
public class MigrateH2ToMySQL {
    static final String[] TABLES={"accounts","devices","ledger_entries","monthly_budgets","saving_goals","recurring_rules"};
    public static void main(String[] args) throws Exception {
        if(args.length!=1) throw new IllegalArgumentException("Provide the H2 backup JDBC URL");
        try(var source=DriverManager.getConnection(args[0],"sa","");
            var target=DriverManager.getConnection(System.getenv("PFS_MYSQL_URL"),System.getenv("PFS_MYSQL_USER"),System.getenv("PFS_MYSQL_PASSWORD"))) {
            source.setReadOnly(true);
            for(String table:TABLES) if(count(target,table)!=0) throw new IllegalStateException("Target must be empty: "+table);
            try(var s=target.createStatement()) {
                s.execute("CREATE TABLE IF NOT EXISTS legacy_h2_payments (id BIGINT PRIMARY KEY,amount NUMERIC(12,0) NOT NULL,event_id VARCHAR(255),merchant VARCHAR(255) NOT NULL,received_at DATETIME(6) NOT NULL,source VARCHAR(32) NOT NULL)");
            }
            if(count(target,"legacy_h2_payments")!=0) throw new IllegalStateException("Legacy archive already populated; refusing repeat import");
            target.setAutoCommit(false);
            try {
                for(String table:TABLES) copy(source,target,table,table);
                copy(source,target,"payments","legacy_h2_payments");
                target.commit();
                System.out.println("Import committed. Original H2 file unchanged.");
            } catch(Exception e) {target.rollback();throw e;}
        }
    }
    static long count(Connection c,String table)throws SQLException {
        try(var s=c.createStatement();var r=s.executeQuery("SELECT COUNT(*) FROM "+table)){r.next();return r.getLong(1);}
    }
    static void copy(Connection from,Connection to,String source,String target)throws SQLException {
        try(var s=from.createStatement();var r=s.executeQuery("SELECT * FROM "+source+" ORDER BY id")) {
            var m=r.getMetaData();var columns=new ArrayList<String>();
            for(int i=1;i<=m.getColumnCount();i++) columns.add(m.getColumnName(i).toLowerCase(Locale.ROOT));
            String sql="INSERT INTO "+target+" ("+String.join(",",columns)+") VALUES ("+String.join(",",Collections.nCopies(columns.size(),"?"))+")";
            long n=0;
            try(var insert=to.prepareStatement(sql)) {
                while(r.next()) {
                    for(int i=1;i<=columns.size();i++) {
                        Object value=r.getObject(i);
                        if(value instanceof OffsetDateTime dt)value=dt.withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
                        else if(m.getColumnType(i)==Types.TIMESTAMP){
                            var timestamp=r.getTimestamp(i);
                            value=timestamp==null?null:timestamp.toInstant().atOffset(ZoneOffset.UTC).toLocalDateTime();
                        }
                        else if(m.getColumnType(i)==Types.DATE)value=r.getObject(i,LocalDate.class);
                        else if(m.getColumnTypeName(i).startsWith("ENUM"))value=r.getString(i);
                        insert.setObject(i,value);
                    }
                    insert.executeUpdate();n++;
                }
            }
            if(count(to,target)!=n)throw new SQLException("Count mismatch: "+target);
            System.out.println(source+" -> "+target+": "+n+" rows verified");
        }
    }
}
