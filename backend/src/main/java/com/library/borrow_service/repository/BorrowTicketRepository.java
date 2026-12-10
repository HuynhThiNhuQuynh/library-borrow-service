package com.library.borrow_service.repository;

import com.library.borrow_service.entity.BorrowTicket;
import com.library.borrow_service.enums.BorrowStatus;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface BorrowTicketRepository
        extends JpaRepository<BorrowTicket, Integer> {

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
}