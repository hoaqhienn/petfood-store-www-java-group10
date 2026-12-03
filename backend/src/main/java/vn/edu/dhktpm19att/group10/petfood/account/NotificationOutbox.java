package vn.edu.dhktpm19att.group10.petfood.account;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * An email waiting in the outbox. {@code aggregateId} is the recipient's user id, but it is a plain column rather
 * than a relationship: the row outlives a deleted account (the worker then cancels it), so the table has no
 * foreign key. The worker and the admin screen read it through {@link NotificationRepository}.
 */
@Entity
@Table(name = "notification_outbox")
public class NotificationOutbox {
    @Id
    private UUID id;

    @Column(nullable = false, updatable = false)
    private String type;

    @Column(name = "aggregate_id", nullable = false, updatable = false)
    private long aggregateId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private String payload;

    @Column(nullable = false)
    private String status;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    @Generated
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "sent_at")
    private Instant sentAt;

    protected NotificationOutbox() {}

    public UUID getId() { return id; }
    public String getType() { return type; }
    public long getAggregateId() { return aggregateId; }
    public String getStatus() { return status; }
    public int getAttempts() { return attempts; }
    public Instant getNextAttemptAt() { return nextAttemptAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getSentAt() { return sentAt; }
}
