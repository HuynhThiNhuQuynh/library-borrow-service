/* FILE: BorrowTicket.java - Ánh xạ BorrowTickets sau migration V2. */
package com.library.borrow_service.entity;

import com.library.borrow_service.enums.BorrowStatus;
import com.library.borrow_service.enums.CreationState;
import com.library.borrow_service.enums.MembershipTier;
import com.library.borrow_service.enums.DepositStatus;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;

@Entity
@Table(name = "BorrowTickets")
public class BorrowTicket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "Id")
    private Integer id;

    // ID tham chiếu sang User Service, không tạo khóa ngoại
    @Column(name = "UserId", nullable = false)
    private Integer userId;

    @Column(name = "BorrowDate", nullable = false)
    private LocalDateTime borrowDate;

    @Column(name = "DueDate", nullable = false)
    private LocalDateTime dueDate;

    @Column(name = "ReturnDate")
    private LocalDateTime returnDate;

    @Column(name = "TotalDepositAmount", nullable = false,
            precision = 12, scale = 2)
    private BigDecimal totalDepositAmount = BigDecimal.ZERO;

    @Column(name = "FineAmount", nullable = false,
            precision = 12, scale = 2)
    private BigDecimal fineAmount = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "DepositStatus", nullable = false, length = 20)
    private DepositStatus depositStatus = DepositStatus.HOLDING;

    @Enumerated(EnumType.STRING)
    @Column(name = "Status", nullable = false, length = 20)
    private BorrowStatus status = BorrowStatus.PENDING;

    @Column(name = "Note", length = 250)
    private String note;

    @Column(name = "CreatedAt", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "UpdatedAt", nullable = false)
    private LocalDateTime updatedAt;

    // Các trường của migration V2; không thay đổi DTO truy vấn cũ.
    @Column(name = "ReservationId")
    private Integer reservationId;

    @Column(name = "BorrowReference", length = 100)
    private String borrowReference;

    @Enumerated(EnumType.STRING)
    @Column(name = "CreationState", nullable = false, length = 16)
    private CreationState creationState = CreationState.LEGACY;

    @Column(name = "CreateRequestKey", length = 100)
    private String createRequestKey;

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.CHAR)
    @Column(name = "CreateRequestHash", length = 64)
    private String createRequestHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "MembershipTierApplied", length = 20)
    private MembershipTier membershipTierApplied;

    @Column(name = "BorrowDays")
    private Integer borrowDays;

    @Column(name = "PackageVersion")
    private Integer packageVersion;

    @Column(name = "OriginalDepositAmount", precision = 12, scale = 2)
    private BigDecimal originalDepositAmount;

    @Column(name = "DepositDiscountPercent", precision = 5, scale = 2)
    private BigDecimal depositDiscountPercent;

    @Column(name = "OverdueFinePerDay", precision = 12, scale = 2)
    private BigDecimal overdueFinePerDay;

    @Column(name = "ApprovedBy")
    private Integer approvedBy;

    @Column(name = "ApprovedAt")
    private LocalDateTime approvedAt;

    @Column(name = "LibrarianNote", length = 250)
    private String librarianNote;

    @Column(name = "RejectedBy")
    private Integer rejectedBy;

    @Column(name = "RejectedAt")
    private LocalDateTime rejectedAt;

    @Column(name = "RejectReason", length = 250)
    private String rejectReason;

    @Column(name = "ReturnedBy")
    private Integer returnedBy;

    @Column(name = "ReturnNote", length = 250)
    private String returnNote;

    @Column(name = "OverdueDays")
    private Integer overdueDays;

    @Column(name = "OverdueFineAmount", precision = 12, scale = 2)
    private BigDecimal overdueFineAmount;

    @Column(name = "DamageFeeAmount", precision = 12, scale = 2)
    private BigDecimal damageFeeAmount;

    @Column(name = "RefundedAmount", precision = 12, scale = 2)
    private BigDecimal refundedAmount;

    @Column(name = "FinePaidAmount", nullable = false, precision = 12, scale = 2)
    private BigDecimal finePaidAmount = BigDecimal.ZERO;

    public BorrowTicket() {
    }

    // Thiết lập thời gian khi tạo phiếu mượn
    @PrePersist
    public void prePersist() {
        LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh"));

        if (borrowDate == null) {
            borrowDate = now;
        }

        createdAt = now;
        updatedAt = now;
    }

    // Cập nhật thời gian khi chỉnh sửa phiếu
    @PreUpdate
    public void preUpdate() {
        updatedAt = LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh"));
    }

    // Getter và Setter
    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public Integer getUserId() {
        return userId;
    }

    public void setUserId(Integer userId) {
        this.userId = userId;
    }

    public LocalDateTime getBorrowDate() {
        return borrowDate;
    }

    public void setBorrowDate(LocalDateTime borrowDate) {
        this.borrowDate = borrowDate;
    }

    public LocalDateTime getDueDate() {
        return dueDate;
    }

    public void setDueDate(LocalDateTime dueDate) {
        this.dueDate = dueDate;
    }

    public LocalDateTime getReturnDate() {
        return returnDate;
    }

    public void setReturnDate(LocalDateTime returnDate) {
        this.returnDate = returnDate;
    }

    public BigDecimal getTotalDepositAmount() {
        return totalDepositAmount;
    }

    public void setTotalDepositAmount(BigDecimal totalDepositAmount) {
        this.totalDepositAmount = totalDepositAmount;
    }

    public BigDecimal getFineAmount() {
        return fineAmount;
    }

    public void setFineAmount(BigDecimal fineAmount) {
        this.fineAmount = fineAmount;
    }

    public DepositStatus getDepositStatus() {
        return depositStatus;
    }

    public void setDepositStatus(DepositStatus depositStatus) {
        this.depositStatus = depositStatus;
    }

    public BorrowStatus getStatus() {
        return status;
    }

    public void setStatus(BorrowStatus status) {
        this.status = status;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
    public Integer getReservationId() { return reservationId; }
    public void setReservationId(Integer reservationId) { this.reservationId = reservationId; }

    public String getBorrowReference() { return borrowReference; }
    public void setBorrowReference(String borrowReference) { this.borrowReference = borrowReference; }

    public CreationState getCreationState() { return creationState; }
    public void setCreationState(CreationState creationState) { this.creationState = creationState; }

    public String getCreateRequestKey() { return createRequestKey; }
    public void setCreateRequestKey(String createRequestKey) { this.createRequestKey = createRequestKey; }

    public String getCreateRequestHash() { return createRequestHash; }
    public void setCreateRequestHash(String createRequestHash) { this.createRequestHash = createRequestHash; }

    public MembershipTier getMembershipTierApplied() { return membershipTierApplied; }
    public void setMembershipTierApplied(MembershipTier membershipTierApplied) { this.membershipTierApplied = membershipTierApplied; }

    public Integer getBorrowDays() { return borrowDays; }
    public void setBorrowDays(Integer borrowDays) { this.borrowDays = borrowDays; }

    public Integer getPackageVersion() { return packageVersion; }
    public void setPackageVersion(Integer packageVersion) { this.packageVersion = packageVersion; }

    public BigDecimal getOriginalDepositAmount() { return originalDepositAmount; }
    public void setOriginalDepositAmount(BigDecimal originalDepositAmount) { this.originalDepositAmount = originalDepositAmount; }

    public BigDecimal getDepositDiscountPercent() { return depositDiscountPercent; }
    public void setDepositDiscountPercent(BigDecimal depositDiscountPercent) { this.depositDiscountPercent = depositDiscountPercent; }

    public BigDecimal getOverdueFinePerDay() { return overdueFinePerDay; }
    public void setOverdueFinePerDay(BigDecimal overdueFinePerDay) { this.overdueFinePerDay = overdueFinePerDay; }

    public Integer getApprovedBy() { return approvedBy; }
    public void setApprovedBy(Integer approvedBy) { this.approvedBy = approvedBy; }

    public LocalDateTime getApprovedAt() { return approvedAt; }
    public void setApprovedAt(LocalDateTime approvedAt) { this.approvedAt = approvedAt; }

    public String getLibrarianNote() { return librarianNote; }
    public void setLibrarianNote(String librarianNote) { this.librarianNote = librarianNote; }

    public Integer getRejectedBy() { return rejectedBy; }
    public void setRejectedBy(Integer rejectedBy) { this.rejectedBy = rejectedBy; }

    public LocalDateTime getRejectedAt() { return rejectedAt; }
    public void setRejectedAt(LocalDateTime rejectedAt) { this.rejectedAt = rejectedAt; }

    public String getRejectReason() { return rejectReason; }
    public void setRejectReason(String rejectReason) { this.rejectReason = rejectReason; }

    public Integer getReturnedBy() { return returnedBy; }
    public void setReturnedBy(Integer returnedBy) { this.returnedBy = returnedBy; }

    public String getReturnNote() { return returnNote; }
    public void setReturnNote(String returnNote) { this.returnNote = returnNote; }

    public Integer getOverdueDays() { return overdueDays; }
    public void setOverdueDays(Integer overdueDays) { this.overdueDays = overdueDays; }

    public BigDecimal getOverdueFineAmount() { return overdueFineAmount; }
    public void setOverdueFineAmount(BigDecimal overdueFineAmount) { this.overdueFineAmount = overdueFineAmount; }

    public BigDecimal getDamageFeeAmount() { return damageFeeAmount; }
    public void setDamageFeeAmount(BigDecimal damageFeeAmount) { this.damageFeeAmount = damageFeeAmount; }

    public BigDecimal getRefundedAmount() { return refundedAmount; }
    public void setRefundedAmount(BigDecimal refundedAmount) { this.refundedAmount = refundedAmount; }

    public BigDecimal getFinePaidAmount() { return finePaidAmount; }
    public void setFinePaidAmount(BigDecimal finePaidAmount) { this.finePaidAmount = finePaidAmount; }

    // LEGACY vẫn đọc được; CREATING/FAILED chỉ dành cho điều phối nội bộ.
    public boolean isVisible() { return creationState == CreationState.LEGACY || creationState == CreationState.READY; }
}
