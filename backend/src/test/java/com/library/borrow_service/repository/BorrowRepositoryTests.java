/*
 * ============================================================
 * FILE: BorrowRepositoryTests.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: Data Access Testing
 *
 * VAI TRÒ:
 * - Kiểm thử khả năng truy cập PostgreSQL của các Repository.
 * - Kiểm tra ánh xạ giữa Entity Java và các bảng trong BorrowDB.
 * - Kiểm tra các thao tác đọc, thêm, cập nhật và xóa dữ liệu.
 * - Kiểm tra quan hệ khóa ngoại giữa BorrowTickets và BorrowDetails.
 *
 * LƯU Ý:
 * - Đây là file kiểm thử, không chứa logic nghiệp vụ chính thức.
 * - Các thay đổi dữ liệu trong mỗi bài test sẽ được rollback.
 * - Không cung cấp API cho Web hoặc Android.
 * ============================================================
 */

package com.library.borrow_service.repository;

import com.library.borrow_service.entity.BorrowTicket;
import com.library.borrow_service.entity.BorrowDetail;
import com.library.borrow_service.enums.BorrowStatus;
import com.library.borrow_service.enums.DepositStatus;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// Khởi tạo Spring Application Context để kiểm thử với cấu hình thực tế
@SpringBootTest

// Mỗi bài test chạy trong một transaction riêng.
// Spring Test tự động rollback transaction sau khi test kết thúc.
@Transactional
class BorrowRepositoryTests extends com.library.borrow_service.security.JwtTestSupport {

    // Repository quản lý dữ liệu phiếu mượn
    @Autowired
    private BorrowTicketRepository borrowTicketRepository;

    // Repository quản lý danh sách sách thuộc phiếu mượn
    @Autowired
    private BorrowDetailRepository borrowDetailRepository;

    // EntityManager hỗ trợ đồng bộ và làm mới Persistence Context
    @Autowired
    private EntityManager entityManager;


    // ========================================================
    // DB-01: KIỂM TRA ĐỌC DỮ LIỆU PHIẾU MƯỢN
    // ========================================================

    @Test
    @DisplayName("DB-01: Doc danh sach phieu muon")
    void testFindAllBorrowTickets() {

        // Truy vấn toàn bộ phiếu mượn đang tồn tại trong BorrowDB
        List<BorrowTicket> tickets =
                borrowTicketRepository.findAll();

        // Kiểm tra kết quả truy vấn không bị null
        assertNotNull(tickets);

        // Database phải có ít nhất một phiếu từ dữ liệu mẫu
        assertFalse(tickets.isEmpty());

        // In dữ liệu ra Terminal để kiểm tra trực quan
        for (BorrowTicket ticket : tickets) {

            System.out.println("-------------------------");
            System.out.println("Ticket ID: " + ticket.getId());
            System.out.println("User ID: " + ticket.getUserId());
            System.out.println("Status: " + ticket.getStatus());
            System.out.println("Deposit: "
                    + ticket.getTotalDepositAmount());
            System.out.println("Due Date: "
                    + ticket.getDueDate());
        }
    }


    // ========================================================
    // DB-02: KIỂM TRA ĐỌC CHI TIẾT PHIẾU MƯỢN
    // ========================================================

    @Test
    @DisplayName("DB-02: Doc danh sach chi tiet phieu muon")
    void testFindAllBorrowDetails() {

        // Lấy toàn bộ bản ghi từ bảng BorrowDetails
        List<BorrowDetail> details =
                borrowDetailRepository.findAll();

        // Kiểm tra dữ liệu mẫu đã được khởi tạo
        assertNotNull(details);
        assertFalse(details.isEmpty());

        // Hiển thị thông tin từng sách thuộc phiếu mượn
        for (BorrowDetail detail : details) {

            System.out.println("-------------------------");
            System.out.println("Detail ID: " + detail.getId());
            System.out.println("Book ID: " + detail.getBookId());
            System.out.println("Quantity: " + detail.getQuantity());
            System.out.println("Rental Price: "
                    + detail.getUnitRentalPrice());
            System.out.println("Deposit Price: "
                    + detail.getUnitDepositPrice());
        }
    }


    // ========================================================
    // DB-03: KIỂM TRA TRUY VẤN THEO USER ID
    // ========================================================

    @Test
    @DisplayName("DB-03: Tim lich su muon theo User ID")
    void testFindTicketsByUserId() {

        // UserId = 3 là độc giả trong dữ liệu mẫu của nhóm
        Integer userId = 3;

        // Truy vấn lịch sử mượn, sắp xếp mới nhất trước
        List<BorrowTicket> tickets =
                borrowTicketRepository
                        .findByUserIdOrderByCreatedAtDesc(userId);

        assertFalse(tickets.isEmpty());

        // Đảm bảo tất cả kết quả đều thuộc đúng độc giả
        for (BorrowTicket ticket : tickets) {

            assertEquals(userId, ticket.getUserId());

            System.out.println(
                    "Ticket ID: " + ticket.getId()
                    + " | User ID: " + ticket.getUserId()
                    + " | Status: " + ticket.getStatus()
            );
        }

        // Kiểm tra thứ tự CreatedAt giảm dần
        for (int i = 1; i < tickets.size(); i++) {

            LocalDateTime previous =
                    tickets.get(i - 1).getCreatedAt();

            LocalDateTime current =
                    tickets.get(i).getCreatedAt();

            assertFalse(previous.isBefore(current));
        }
    }


    // ========================================================
    // DB-04: KIỂM TRA TRUY VẤN THEO TRẠNG THÁI
    // ========================================================

    @Test
    @DisplayName("DB-04: Tim phieu muon dang cho duyet")
    void testFindTicketsByStatus() {

        // Chỉ lấy những phiếu có trạng thái PENDING
        List<BorrowTicket> tickets =
                borrowTicketRepository
                        .findByStatus(BorrowStatus.PENDING);

        // Dữ liệu mẫu ban đầu có một phiếu PENDING
        assertFalse(tickets.isEmpty());

        // Kiểm tra từng kết quả có đúng trạng thái yêu cầu
        for (BorrowTicket ticket : tickets) {

            assertEquals(
                    BorrowStatus.PENDING,
                    ticket.getStatus()
            );
        }

        System.out.println(
                "Total pending tickets: " + tickets.size()
        );
    }


    // ========================================================
    // DB-05: KIỂM TRA QUAN HỆ GIỮA HAI ENTITY
    // ========================================================

    @Test
    @DisplayName("DB-05: Kiem tra quan he Ticket - Detail")
    void testTicketDetailRelationship() {

        // Tìm phiếu mượn mẫu của độc giả có UserId = 3
        List<BorrowTicket> tickets =
                borrowTicketRepository
                        .findByUserIdOrderByCreatedAtDesc(3);

        assertFalse(tickets.isEmpty());

        BorrowTicket ticket = tickets.get(0);

        // Lấy danh sách sách thuộc phiếu vừa tìm được
        List<BorrowDetail> details =
                borrowDetailRepository
                        .findByBorrowTicket_Id(ticket.getId());

        assertFalse(details.isEmpty());

        // Kiểm tra khóa ngoại của từng chi tiết phiếu mượn
        for (BorrowDetail detail : details) {

            assertNotNull(detail.getBorrowTicket());

            assertEquals(
                    ticket.getId(),
                    detail.getBorrowTicket().getId()
            );

            System.out.println(
                    "Ticket ID: " + ticket.getId()
                    + " | Book ID: " + detail.getBookId()
            );
        }
    }


    // ========================================================
    // DB-06: KIỂM TRA THÊM DỮ LIỆU BẰNG JPA
    // ========================================================

    @Test
    @DisplayName("DB-06: Them phieu muon va chi tiet")
    void testInsertBorrowTicketAndDetail() {

        // Tạo phiếu mượn thử nghiệm
        BorrowTicket ticket = createTestTicket();

        // Tạo chi tiết sách thuộc phiếu thử nghiệm
        BorrowDetail detail = createTestDetail(ticket);

        // Xóa cache cấp một của Hibernate để lần truy vấn tiếp theo
        // phải đọc lại dữ liệu thực tế từ PostgreSQL
        entityManager.clear();

        // Kiểm tra phiếu đã được ghi xuống database
        BorrowTicket savedTicket =
                borrowTicketRepository
                        .findById(ticket.getId())
                        .orElseThrow();

        // Kiểm tra chi tiết phiếu đã được ghi xuống database
        BorrowDetail savedDetail =
                borrowDetailRepository
                        .findById(detail.getId())
                        .orElseThrow();

        // Kiểm tra các giá trị sau khi đọc lại
        assertEquals(3, savedTicket.getUserId());

        assertEquals(
                BorrowStatus.PENDING,
                savedTicket.getStatus()
        );

        assertEquals(
                ticket.getId(),
                savedDetail.getBorrowTicket().getId()
        );

        // compareTo được dùng để so sánh giá trị tiền,
        // tránh khác biệt về số chữ số thập phân của BigDecimal
        assertEquals(
                0,
                new BigDecimal("100000.00")
                        .compareTo(savedTicket.getTotalDepositAmount())
        );

        System.out.println(
                "Insert success - Ticket ID: " + ticket.getId()
        );
    }


    // ========================================================
    // DB-07: KIỂM TRA CẬP NHẬT DỮ LIỆU
    // ========================================================

    @Test
    @DisplayName("DB-07: Cap nhat trang thai phieu muon")
    void testUpdateBorrowTicketStatus() {

        // Tạo phiếu thử nghiệm có trạng thái PENDING
        BorrowTicket ticket = createTestTicket();

        Integer ticketId = ticket.getId();

        // Thay đổi trạng thái phiếu để kiểm tra thao tác UPDATE
        // Đây chỉ là kiểm thử Repository, chưa phải nghiệp vụ duyệt
        ticket.setStatus(BorrowStatus.APPROVED);

        // saveAndFlush đồng bộ thay đổi xuống PostgreSQL ngay
        borrowTicketRepository.saveAndFlush(ticket);

        // Xóa Persistence Context để đọc lại từ database
        entityManager.clear();

        BorrowTicket updatedTicket =
                borrowTicketRepository
                        .findById(ticketId)
                        .orElseThrow();

        // Kiểm tra trạng thái sau khi cập nhật
        assertEquals(
                BorrowStatus.APPROVED,
                updatedTicket.getStatus()
        );

        // Kiểm tra trường thời gian cập nhật tồn tại
        assertNotNull(updatedTicket.getUpdatedAt());

        System.out.println(
                "Update success - Status: "
                        + updatedTicket.getStatus()
        );
    }


    // ========================================================
    // DB-08: KIỂM TRA XÓA VÀ ON DELETE CASCADE
    // ========================================================

    /**
     * VAI TRÒ:
     * Kiểm tra ràng buộc ON DELETE CASCADE tại PostgreSQL.
     *
     * MỤC ĐÍCH:
     * - Khi xóa một phiếu mượn trong BorrowTickets,
     *   PostgreSQL phải tự động xóa các chi tiết tương ứng
     *   trong BorrowDetails.
     * - Kiểm tra tính toàn vẹn của khóa ngoại nội bộ BorrowDB.
     *
     * LƯU Ý:
     * - Sử dụng Native SQL để kiểm tra trực tiếp ràng buộc CSDL,
     *   không phụ thuộc vào cơ chế Cascade của Hibernate.
     * - Dữ liệu kiểm thử được rollback sau khi test kết thúc.
     */
    @Test
    @DisplayName("DB-08: Kiem tra rang buoc ON DELETE CASCADE")
    void testDeleteBorrowTicketCascade() {

        // Bước 1: Tạo phiếu mượn thử nghiệm
        BorrowTicket ticket = createTestTicket();

        // Bước 2: Tạo chi tiết sách thuộc phiếu mượn
        BorrowDetail detail = createTestDetail(ticket);

        // Lưu lại ID để truy vấn sau khi xóa
        Integer ticketId = ticket.getId();
        Integer detailId = detail.getId();

        // Bước 3: Kiểm tra dữ liệu đã tồn tại trong database
        assertTrue(
                borrowTicketRepository.existsById(ticketId),
                "Phieu muon phai ton tai truoc khi xoa"
        );

        assertTrue(
                borrowDetailRepository.existsById(detailId),
                "Chi tiet phieu muon phai ton tai truoc khi xoa"
        );

        // Bước 4: Đồng bộ toàn bộ thay đổi xuống PostgreSQL
        entityManager.flush();

        // Xóa Persistence Context để Hibernate không tiếp tục
        // quản lý các Entity đã được tạo trong bài kiểm thử
        entityManager.clear();

        // Bước 5: Thực hiện câu lệnh DELETE trực tiếp tại PostgreSQL.
        // Không xóa BorrowDetails bằng Java vì mục đích của bài test
        // là kiểm tra khả năng tự động xóa của ON DELETE CASCADE.
        int deletedRows = entityManager.createNativeQuery(
                "DELETE FROM \"BorrowTickets\" WHERE \"Id\" = :ticketId"
        )
        .setParameter("ticketId", ticketId)
        .executeUpdate();

        // Đảm bảo câu lệnh DELETE đã xóa đúng một phiếu mượn
        assertEquals(
                1,
                deletedRows,
                "Phai xoa dung mot phieu muon"
        );

        // Bước 6: Làm sạch Persistence Context trước khi truy vấn lại
        entityManager.clear();

        // Bước 7: Kiểm tra phiếu mượn cha đã bị xóa
        assertFalse(
                borrowTicketRepository.existsById(ticketId),
                "Phieu muon khong duoc ton tai sau khi xoa"
        );

        // Bước 8: Kiểm tra chi tiết phiếu mượn đã được PostgreSQL
        // tự động xóa thông qua ràng buộc ON DELETE CASCADE
        assertFalse(
                borrowDetailRepository.existsById(detailId),
                "Chi tiet phai duoc xoa tu dong boi ON DELETE CASCADE"
        );

        // Hiển thị kết quả kiểm thử
        System.out.println("-------------------------");
        System.out.println("DB-08: PASSED");
        System.out.println("Deleted Ticket ID: " + ticketId);
        System.out.println("Deleted Detail ID: " + detailId);
        System.out.println("ON DELETE CASCADE: SUCCESS");
        System.out.println("-------------------------");
    }


    // ========================================================
    // CÁC PHƯƠNG THỨC HỖ TRỢ TẠO DỮ LIỆU KIỂM THỬ
    // ========================================================

    /**
     * Tạo một phiếu mượn thử nghiệm trong BorrowDB.
     *
     * Phương thức chỉ phục vụ các bài kiểm thử Repository.
     * Không thực hiện gọi User Service, Book Service hoặc Admin Service.
     *
     * @return Phiếu mượn đã được lưu và cấp khóa chính.
     */
    private BorrowTicket createTestTicket() {

        LocalDateTime now = LocalDateTime.now();

        BorrowTicket ticket = new BorrowTicket();

        // Tham chiếu đến độc giả trong dữ liệu mẫu
        ticket.setUserId(3);

        // Thiết lập thời gian mượn và hạn trả
        ticket.setBorrowDate(now);
        ticket.setDueDate(now.plusDays(14));

        // Thiết lập các giá trị tài chính thử nghiệm
        ticket.setTotalDepositAmount(
                new BigDecimal("100000.00")
        );

        ticket.setFineAmount(BigDecimal.ZERO);

        // Thiết lập trạng thái ban đầu
        ticket.setDepositStatus(DepositStatus.HOLDING);
        ticket.setStatus(BorrowStatus.PENDING);

        ticket.setNote("Repository integration test");

        // Lưu và đồng bộ ngay để nhận ID do PostgreSQL sinh
        return borrowTicketRepository.saveAndFlush(ticket);
    }


    /**
     * Tạo một chi tiết sách thuộc phiếu mượn thử nghiệm.
     *
     * @param ticket Phiếu mượn cha đã tồn tại trong BorrowDB.
     * @return Chi tiết phiếu mượn đã được lưu.
     */
    private BorrowDetail createTestDetail(BorrowTicket ticket) {

        BorrowDetail detail = new BorrowDetail();

        // Thiết lập quan hệ khóa ngoại với phiếu mượn cha
        detail.setBorrowTicket(ticket);

        // Tham chiếu đến sách mẫu có BookId = 1
        detail.setBookId(1);

        detail.setQuantity(1);

        // Thiết lập đơn giá tại thời điểm tạo phiếu
        detail.setUnitRentalPrice(BigDecimal.ZERO);

        detail.setUnitDepositPrice(
                new BigDecimal("100000.00")
        );

        return borrowDetailRepository.saveAndFlush(detail);
    }
}