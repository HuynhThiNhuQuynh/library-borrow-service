/*
 * FILE: BorrowOperation.java - Nhật ký điều phối V2.
 * Payload JSONB chỉ chứa dữ liệu nghiệp vụ phục vụ replay, tuyệt đối không lưu JWT/key.
 * Khóa hàng PostgreSQL bảo đảm một worker xử lý một thao tác tại mỗi thời điểm.
 */
package com.library.borrow_service.entity;

import com.library.borrow_service.enums.OperationState;
import com.library.borrow_service.enums.OperationType;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "BorrowOperations")
public class BorrowOperation {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "Id") private Long id;
    @Column(name = "BorrowTicketId", nullable = false) private Integer borrowTicketId;
    @Enumerated(EnumType.STRING)
    @Column(name = "OperationType", nullable = false, length = 16) private OperationType operationType;
    @Enumerated(EnumType.STRING)
    @Column(name = "OperationState", nullable = false, length = 20) private OperationState operationState = OperationState.RUNNING;
    @Column(name = "Phase", nullable = false, length = 40) private String phase;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "Payload", nullable = false) private String payload = "{}";
    @Column(name = "AttemptCount", nullable = false) private int attemptCount;
    @Column(name = "LastErrorCode", length = 80) private String lastErrorCode;
    @Column(name = "NextRetryAt") private Instant nextRetryAt;
    @Column(name = "LeaseToken") private UUID leaseToken;
    @Column(name = "LeaseUntil") private Instant leaseUntil;
    @Column(name = "CreatedAt", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "UpdatedAt", nullable = false) private Instant updatedAt;

    @PrePersist void created() { createdAt = Instant.now(); updatedAt = createdAt; }
    @PreUpdate void updated() { updatedAt = Instant.now(); }
    public Long getId() { return id; }
    public Integer getBorrowTicketId() { return borrowTicketId; }
    public void setBorrowTicketId(Integer v) { borrowTicketId = v; }
    public OperationType getOperationType() { return operationType; }
    public void setOperationType(OperationType v) { operationType = v; }
    public OperationState getOperationState() { return operationState; }
    public void setOperationState(OperationState v) { operationState = v; }
    public String getPhase() { return phase; }
    public void setPhase(String v) { phase = v; }
    public String getPayload() { return payload; }
    public void setPayload(String v) { payload = v; }
    public int getAttemptCount() { return attemptCount; }
    public void setAttemptCount(int v) { attemptCount = v; }
    public String getLastErrorCode() { return lastErrorCode; }
    public void setLastErrorCode(String v) { lastErrorCode = v; }
    public Instant getNextRetryAt() { return nextRetryAt; }
    public void setNextRetryAt(Instant v) { nextRetryAt = v; }
    public UUID getLeaseToken() { return leaseToken; }
    public void setLeaseToken(UUID v) { leaseToken = v; }
    public Instant getLeaseUntil() { return leaseUntil; }
    public void setLeaseUntil(Instant v) { leaseUntil = v; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
