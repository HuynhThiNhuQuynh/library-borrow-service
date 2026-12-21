/*
 * FILE: GlobalExceptionHandlerTests.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: Exception Handling Testing
 *
 * VAI TRÒ:
 * - Kiểm thử cơ chế xử lý ngoại lệ tập trung.
 * - Kiểm tra HTTP Status và cấu trúc JSON Response.
 * - Đảm bảo thông tin lỗi nội bộ không bị lộ ra Client.
 * - Kiểm tra Validation khi tiếp nhận HTTP Request.
 *
 * PHƯƠNG PHÁP:
 * - Sử dụng JUnit 5 và MockMvc Standalone.
 * - Sử dụng Controller giả lập chỉ dành cho kiểm thử.
 * - Không khởi tạo toàn bộ Spring Application Context.
 * - Không kết nối PostgreSQL hoặc các Service khác.
 *
 * LƯU Ý:
 * - Controller giả lập không phải API nghiệp vụ thật.
 * - Các Endpoint kiểm thử không được triển khai Production.
 */

package com.library.borrow_service.exception;

import com.library.borrow_service.dto.request.CreateBorrowRequest;
import com.library.borrow_service.enums.ErrorCode;

import jakarta.validation.Valid;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;

import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class GlobalExceptionHandlerTests {

    // MockMvc mô phỏng quá trình gửi HTTP Request.
    private MockMvc mockMvc;

    // Bộ Validator kiểm tra dữ liệu Request DTO.
    private LocalValidatorFactoryBean validator;

    /**
     * Khởi tạo môi trường trước mỗi bài kiểm thử.
     */
    @BeforeEach
    void setUp() {

        validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();

        // Đăng ký Controller giả lập và Exception Handler thật.
        mockMvc = MockMvcBuilders
                .standaloneSetup(new TestController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    /**
     * Giải phóng tài nguyên Validator sau mỗi bài test.
     */
    @AfterEach
    void tearDown() {
        validator.close();
    }

    // =====================================================
    // EX-01: KHÔNG TÌM THẤY PHIẾU MƯỢN
    // =====================================================

    @Test
    @DisplayName("EX-01: Borrow ticket not found - HTTP 404")
    void testBorrowTicketNotFound() throws Exception {

        mockMvc.perform(get("/test/not-found"))

                // Kiểm tra HTTP Status.
                .andExpect(status().isNotFound())

                // Kiểm tra mã lỗi trong JSON.
                .andExpect(jsonPath("$.messageCode")
                        .value("BORROW_TICKET_NOT_FOUND"))

                // Kiểm tra trường message tồn tại.
                .andExpect(jsonPath("$.message").exists())

                // Lỗi nghiệp vụ không cần details.
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data").hasJsonPath())
                .andExpect(jsonPath("$.data")
                        .value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.details").doesNotHaveJsonPath());
    }

    // =====================================================
    // EX-02: KHÔNG ĐỦ TIỀN CỌC
    // =====================================================

    @Test
    @DisplayName("EX-02: Insufficient deposit - HTTP 400")
    void testInsufficientDeposit() throws Exception {

        mockMvc.perform(get("/test/insufficient-deposit"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.messageCode")
                        .value("INSUFFICIENT_DEPOSIT_BALANCE"))
                .andExpect(jsonPath("$.message")
                        .value("Vui lòng nạp thêm 250.000đ"));
    }

    // =====================================================
    // EX-03: CÓ PHIẾU MƯỢN QUÁ HẠN
    // =====================================================

    @Test
    @DisplayName("EX-03: Overdue borrow exists - HTTP 409")
    void testOverdueBorrow() throws Exception {

        mockMvc.perform(get("/test/overdue"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.messageCode")
                        .value("OVERDUE_BORROW_EXISTS"));
    }

    // =====================================================
    // EX-04: DỊCH VỤ LIÊN KẾT KHÔNG PHẢN HỒI
    // =====================================================

    @Test
    @DisplayName("EX-04: Service unavailable - HTTP 503")
    void testServiceUnavailable() throws Exception {

        mockMvc.perform(get("/test/unavailable"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.messageCode")
                        .value("SERVICE_UNAVAILABLE"));
    }

    // =====================================================
    // EX-05: LỖI VALIDATION REQUEST BODY
    // =====================================================

    @Test
    @DisplayName("EX-05: Invalid request body - HTTP 400")
    void testValidationError() throws Exception {

        // Số ngày mượn và số lượng sách đều không hợp lệ.
        String requestBody = """
                {
                    "borrowDays": 0,
                    "items": [
                        {
                            "bookId": 1,
                            "quantity": -1
                        }
                    ]
                }
                """;

        mockMvc.perform(post("/test/validation")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))

                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.messageCode")
                        .value("VALIDATION_ERROR"))

                .andExpect(jsonPath("$.success").value(false))

                .andExpect(jsonPath(
                        "$.data.errors[?(@.field == 'borrowDays' && @.code == 'POSITIVE')]"
                ).isNotEmpty())

                .andExpect(jsonPath(
                        "$.data.errors[?(@.field == 'items[0].quantity' && @.code == 'POSITIVE')]"
                ).isNotEmpty());
    }

    // =====================================================
    // EX-06: JSON SAI CÚ PHÁP
    // =====================================================

    @Test
    @DisplayName("EX-06: Malformed JSON - HTTP 400")
    void testMalformedJson() throws Exception {

        // JSON cố ý thiếu dấu ngoặc đóng.
        String invalidJson = "{\"borrowDays\": 14";

        mockMvc.perform(post("/test/validation")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidJson))

                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.messageCode")
                        .value("INVALID_REQUEST"));
    }

    // =====================================================
    // EX-07: THAM SỐ ID SAI KIỂU DỮ LIỆU
    // =====================================================

    @Test
    @DisplayName("EX-07: Invalid path parameter - HTTP 400")
    void testInvalidPathParameter() throws Exception {

        // Controller yêu cầu ID kiểu Integer,
        // nhưng Request truyền chuỗi abc.
        mockMvc.perform(get("/test/tickets/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.messageCode")
                        .value("INVALID_REQUEST"));
    }

    // =====================================================
    // EX-08: XUNG ĐỘT DỮ LIỆU
    // =====================================================

    @Test
    @DisplayName("EX-08: Database conflict - HTTP 409")
    void testDatabaseConflict() throws Exception {

        mockMvc.perform(get("/test/database-conflict"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.messageCode")
                        .value("DATA_CONFLICT"))

                // Đảm bảo không trả thông báo SQL gốc.
                .andExpect(jsonPath("$.message")
                        .value("Dữ liệu đang bị xung đột"));
    }

    // =====================================================
    // EX-09: LỖI NỘI BỘ KHÔNG XÁC ĐỊNH
    // =====================================================

    @Test
    @DisplayName("EX-09: Internal server error - HTTP 500")
    void testUnexpectedException() throws Exception {

        mockMvc.perform(get("/test/internal-error"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.messageCode")
                        .value("INTERNAL_SERVER_ERROR"))

                // Không tiết lộ nội dung ngoại lệ kỹ thuật.
                .andExpect(jsonPath("$.message")
                        .value("Đã xảy ra lỗi nội bộ hệ thống"))

                .andExpect(jsonPath("$.trace").doesNotExist());
    }

    // =====================================================
    // EX-10: PHƯƠNG THỨC HTTP KHÔNG HỢP LỆ
    // =====================================================

    @Test
    @DisplayName("EX-10: Method not allowed - HTTP 405")
    void testMethodNotAllowed() throws Exception {

        // Endpoint chỉ hỗ trợ GET nhưng gửi DELETE.
        mockMvc.perform(delete("/test/not-found"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.messageCode")
                        .value("METHOD_NOT_ALLOWED"));
    }

    // =====================================================
    // CONTROLLER GIẢ LẬP PHỤC VỤ KIỂM THỬ
    // =====================================================

    /**
     * Controller này chủ động tạo ra các ngoại lệ
     * để kiểm tra GlobalExceptionHandler.
     *
     * Chỉ tồn tại trong mã nguồn test.
     * Không được sử dụng như Controller nghiệp vụ thật.
     */
    @RestController
    static class TestController {

        // Giả lập không tìm thấy phiếu mượn.
        @GetMapping("/test/not-found")
        public void notFound() {

            throw new BusinessException(
                    ErrorCode.BORROW_TICKET_NOT_FOUND
            );
        }

        // Giả lập số dư ví không đủ tiền cọc.
        @GetMapping("/test/insufficient-deposit")
        public void insufficientDeposit() {

            throw new BusinessException(
                    ErrorCode.INSUFFICIENT_DEPOSIT_BALANCE,
                    "Vui lòng nạp thêm 250.000đ"
            );
        }

        // Giả lập độc giả có phiếu quá hạn.
        @GetMapping("/test/overdue")
        public void overdue() {

            throw new BusinessException(
                    ErrorCode.OVERDUE_BORROW_EXISTS
            );
        }

        // Giả lập Service liên kết không khả dụng.
        @GetMapping("/test/unavailable")
        public void unavailable() {

            throw new BusinessException(
                    ErrorCode.SERVICE_UNAVAILABLE
            );
        }

        // Kiểm tra Validation của Request DTO thật.
        @PostMapping("/test/validation")
        public void validateRequest(
                @Valid @RequestBody CreateBorrowRequest request
        ) {
            // Không cần xử lý nghiệp vụ trong bài test.
        }

        // Kiểm tra việc chuyển đổi Path Variable.
        @GetMapping("/test/tickets/{id}")
        public void getTicket(
                @PathVariable("id") Integer id
        ) {
            // Không cần truy vấn BorrowDB.
        }

        // Giả lập vi phạm ràng buộc dữ liệu.
        @GetMapping("/test/database-conflict")
        public void databaseConflict() {

            throw new DataIntegrityViolationException(
                    "Simulated database constraint violation"
            );
        }

        // Giả lập lỗi kỹ thuật chưa được xác định.
        @GetMapping("/test/internal-error")
        public void internalError() {

            throw new RuntimeException(
                    "Simulated internal technical error"
            );
        }
    }
}