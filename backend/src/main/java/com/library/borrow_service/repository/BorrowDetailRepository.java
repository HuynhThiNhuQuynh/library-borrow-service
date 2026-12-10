package com.library.borrow_service.repository;

import com.library.borrow_service.entity.BorrowDetail;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface BorrowDetailRepository
        extends JpaRepository<BorrowDetail, Integer> {

    // Lấy danh sách sách thuộc một phiếu mượn
    List<BorrowDetail> findByBorrowTicket_Id(Integer borrowTicketId);

    // Lấy các chi tiết mượn liên quan đến một đầu sách
    List<BorrowDetail> findByBookId(Integer bookId);
}