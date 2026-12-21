package com.library.borrow_service.repository;

import com.library.borrow_service.entity.BorrowTicket;
import com.library.borrow_service.enums.BorrowStatus;
import com.library.borrow_service.enums.CreationState;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Modifying;
import java.math.BigDecimal;
import java.util.Collection;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface BorrowTicketRepository
        extends JpaRepository<BorrowTicket, Integer>, JpaSpecificationExecutor<BorrowTicket> {

    // Chặn hai thao tác trái ngược (APPROVE, REJECT, RETURN) trên cùng phiếu.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from BorrowTicket t where t.id = :id")
    Optional<BorrowTicket> lockForCommand(@Param("id") Integer id);

    // Lấy lịch sử mượn sách của độc giả
    List<BorrowTicket> findByUserIdOrderByCreatedAtDesc(Integer userId);

    // Lấy danh sách phiếu theo trạng thái
    List<BorrowTicket> findByStatus(BorrowStatus status);

    // Lấy phiếu của độc giả theo trạng thái
    List<BorrowTicket> findByUserIdAndStatus(
            Integer userId, BorrowStatus status);

    // Kiểm tra độc giả có phiếu thuộc trạng thái chỉ định hay không
    boolean existsByUserIdAndStatus(
            Integer userId, BorrowStatus status);

    // Tìm các phiếu đã đến hạn nhưng chưa trả
    List<BorrowTicket> findByStatusAndDueDateBefore(
            BorrowStatus status, LocalDateTime dueDate);

    // Dùng cho API kiểm tra tài khoản trước khi Admin xóa mềm.
    // CREATING còn phải chặn xóa tài khoản do có thể đã tác động Book/User.
    @Query("select count(t) from BorrowTicket t where t.userId = :userId and t.status in :statuses and t.creationState <> com.library.borrow_service.enums.CreationState.FAILED")
    long countByUserIdAndStatusIn(@Param("userId") Integer userId, @Param("statuses") Collection<BorrowStatus> statuses);
    @Query("select count(t) from BorrowTicket t where t.status in :statuses and t.creationState in (com.library.borrow_service.enums.CreationState.LEGACY, com.library.borrow_service.enums.CreationState.READY)")
    long countByStatusIn(@Param("statuses") Collection<BorrowStatus> statuses);

    @Query("select count(t) from BorrowTicket t where t.creationState in (com.library.borrow_service.enums.CreationState.LEGACY, com.library.borrow_service.enums.CreationState.READY)")
    long countVisible();

    Optional<BorrowTicket> findByUserIdAndCreateRequestKey(Integer userId, String createRequestKey);

    @Query("select count(t) from BorrowTicket t where t.userId = :userId and t.creationState in (com.library.borrow_service.enums.CreationState.LEGACY, com.library.borrow_service.enums.CreationState.READY) and (t.status = :overdue or (t.status = :approved and t.dueDate < :now))")
    long countUserEffectiveOverdue(@Param("userId") Integer userId, @Param("overdue") BorrowStatus overdue,
            @Param("approved") BorrowStatus approved, @Param("now") LocalDateTime now);

    // Chỉ tải thời điểm tạo, không tải toàn bộ Entity khi thống kê.
    @Query("select t.createdAt from BorrowTicket t where t.createdAt >= :from and t.createdAt <= :to and t.creationState in (com.library.borrow_service.enums.CreationState.LEGACY, com.library.borrow_service.enums.CreationState.READY)")
    List<LocalDateTime> findCreatedTimes(@Param("from") LocalDateTime from,
                                         @Param("to") LocalDateTime to);

    @Query("select count(t) from BorrowTicket t where t.creationState in (com.library.borrow_service.enums.CreationState.LEGACY, com.library.borrow_service.enums.CreationState.READY) and (t.status = :overdue or (t.status = :approved and t.dueDate < :now))")
    long countEffectiveOverdue(@Param("overdue") BorrowStatus overdue,
                               @Param("approved") BorrowStatus approved, @Param("now") LocalDateTime now);

    // Chỉ cộng số tiền phạt đã được ghi nhận của phiếu còn mở; không suy diễn số nợ ví.
    @Query("select sum(t.fineAmount) from BorrowTicket t where t.status in :statuses and t.creationState in (com.library.borrow_service.enums.CreationState.LEGACY, com.library.borrow_service.enums.CreationState.READY)")
    BigDecimal sumOpenFine(@Param("statuses") Collection<BorrowStatus> statuses);

    // Đợt 3: Tiền phạt đã quyết toán nhưng còn thiếu (không phải phạt tạm tính).
    @Query("select sum(t.fineAmount - t.finePaidAmount) from BorrowTicket t where " +
            "t.creationState = com.library.borrow_service.enums.CreationState.READY " +
            "and t.status = com.library.borrow_service.enums.BorrowStatus.RETURNED")
    BigDecimal sumOutstandingConfirmedFine();

    // Cập nhật có điều kiện, tránh ghi đè phiếu đã chuyển RETURNED/REJECTED.
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update BorrowTicket t set t.status = :overdue, t.updatedAt = :now where t.status = :approved and t.dueDate < :now and t.creationState = com.library.borrow_service.enums.CreationState.READY")
    int markOverdue(@Param("approved") BorrowStatus approved, @Param("overdue") BorrowStatus overdue,
                    @Param("now") LocalDateTime now);
}