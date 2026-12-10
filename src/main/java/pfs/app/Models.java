package pfs.app;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.*;

public final class Models {
    private Models() {}
    @Entity @Table(name="accounts")
    public static class Account {
        @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
        @Column(nullable=false,unique=true,length=254) public String email;
        @Column(nullable=false,length=100) public String passwordHash;
        @Column(nullable=false,length=60) public String displayName;
        @Column(nullable=false) public Instant createdAt=Instant.now();
        @Column(nullable=false,length=5) public String settlementTime="21:00";
    }
    @Entity @Table(name="devices")
    public static class Device {
        @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
        @Column(nullable=false) public Long ownerId;
        @Column(nullable=false,length=60) public String name;
        @Column(nullable=false,unique=true,length=64) public String tokenHash;
        @Column(nullable=false) public boolean revoked=false;
        @Column(nullable=false) public Instant createdAt=Instant.now();
    }
    @Entity @Table(name="ledger_entries")
    public static class Entry {
        @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
        @Version public long version;
        @Column(nullable=false) public Long ownerId;
        @Column(nullable=false,precision=12,scale=0) public BigDecimal amount;
        @Column(nullable=false,length=200) public String merchant;
        @Column(nullable=false,length=20) public String kind;
        @Column(nullable=false,length=30) public String category;
        @Column(nullable=false,length=32) public String source;
        @Column(nullable=false) public Instant occurredAt;
        @Column(nullable=false) public Instant receivedAt;
        @Column(length=500) public String note;
        @Column(nullable=false) public boolean settled=false;
        @Column(nullable=false) public boolean deleted=false;
        @Column(unique=true,length=64) public String dedupKey;
        @Column(length=64) public String payloadHash;
        public Instant capturedAt;
        @Column(length=24) public String timeBasis;
        @Column(length=64) public String captureGroup;
        @Column(nullable=false) public boolean duplicateSuspected=false;
        public Long duplicateOfId;
    }
    @Entity @Table(name="monthly_budgets",uniqueConstraints=@UniqueConstraint(columnNames={"owner_id","month_key"}))
    public static class Budget {
        @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
        @Column(nullable=false) public Long ownerId;
        @Column(nullable=false,length=7) public String monthKey;
        @Column(nullable=false,precision=12,scale=0) public BigDecimal amount;
    }
    @Entity @Table(name="saving_goals")
    public static class Goal {
        @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
        @Column(nullable=false) public Long ownerId;
        @Column(nullable=false,length=100) public String title;
        @Column(nullable=false,precision=12,scale=0) public BigDecimal targetAmount;
        @Column(nullable=false,precision=12,scale=0) public BigDecimal savedAmount;
        @Column(nullable=false) public LocalDate targetDate;
    }
    @Entity @Table(name="recurring_rules")
    public static class Recurring {
        @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
        @Column(nullable=false) public Long ownerId;
        @Column(nullable=false,length=200) public String merchant;
        @Column(nullable=false,precision=12,scale=0) public BigDecimal amount;
        @Column(nullable=false,length=20) public String kind;
        @Column(nullable=false,length=30) public String category;
        @Column(nullable=false) public int dayOfMonth;
        @Column(nullable=false) public LocalDate startsOn;
        @Column(nullable=false) public boolean active=true;
    }
}
