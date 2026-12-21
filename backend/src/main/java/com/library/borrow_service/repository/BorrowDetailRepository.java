package com.library.borrow_service.repository;

import com.library.borrow_service.entity.BorrowDetail;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Collection;
import com.library.borrow_service.enums.BorrowStatus;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

@Repository
public interface BorrowDetailRepository
        extends JpaRepository<BorrowDetail, Integer> {

    // Lấy danh sách sách thuộc một phiếu mượn
    List<BorrowDetail> findByBorrowTicket_Id(Integer borrowTicketId);

    // Lấy các chi tiết mượn liên quan đến một đầu sách
    List<BorrowDetail> findByBookId(Integer bookId);

    // Tải chi tiết cho một trang phiếu mượn bằng một truy vấn.
    List<BorrowDetail> findByBorrowTicket_IdInOrderByIdAsc(List<Integer> ticketIds);

    // Cộng số BẢN SÁCH đang mượn/đang tạo, kể cả phiếu LEGACY chưa đối soát.
    // Không tính phiếu FAILED hoặc phiếu đã hoàn tất.
    @Query("select coalesce(sum(d.quantity), 0) from BorrowDetail d where d.borrowTicket.userId = :userId " +
            "and d.borrowTicket.status in :statuses and d.borrowTicket.creationState <> com.library.borrow_service.enums.CreationState.FAILED")
    long countOpenCopies(@Param("userId") Integer userId, @Param("statuses") Collection<BorrowStatus> statuses);
}
