/*
 * FILE: GlobalExceptionHandler.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: Exception Handling
 *
 * VAI TRÒ:
 * - Xử lý tập trung các ngoại lệ trong Spring MVC.
 * - Chuyển đổi ngoại lệ thành HTTP Status và JSON Response.
 * - Xử lý lỗi nghiệp vụ, Validation, JSON, HTTP và CSDL.
 * - Ghi Log lỗi kỹ thuật để hỗ trợ việc kiểm tra Backend.
 *
 * NGUYÊN TẮC:
 * - Không trả Stack Trace hoặc lỗi SQL trực tiếp cho Client.
 * - Không làm lộ thông tin nội bộ của hệ thống.
 * - Sử dụng thống nhất ErrorCode và ErrorResponse.
 *
 * LƯU Ý:
 * - Lỗi phát sinh tại Security Filter sẽ được xử lý riêng
 *   trong giai đoạn xây dựng Spring Security và JWT.
 */

package com.library.borrow_service.exception;

import com.library.borrow_service.dto.response.ErrorResponse;
import com.library.borrow_service.enums.ErrorCode;

import jakarta.validation.ConstraintViolationException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.OptimisticLockingFailureException;

import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;

import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.HttpMediaTypeNotSupportedException;

import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;

import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.servlet.NoHandlerFoundException;

import java.util.LinkedHashMap;
import java.util.Map;

// Áp dụng bộ xử lý ngoại lệ cho toàn bộ REST Controller.
@RestControllerAdvice
public class GlobalExceptionHandler {

    // Logger ghi nhận lỗi kỹ thuật tại Backend.
    private static final Logger log =
            LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // =====================================================
    // 1. XỬ LÝ LỖI NGHIỆP VỤ
    // =====================================================

    /**
     * Tiếp nhận BusinessException được ném ra từ Service.
     *
     * HTTP Status được xác định dựa trên ErrorCode,
     * thay vì luôn trả về HTTP 500.
     */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ErrorResponse> handleBusinessException(
            BusinessException ex
    ) {

        ErrorCode errorCode = ex.getErrorCode();

        // Ghi nhận mã lỗi, không ghi dữ liệu nhạy cảm.
        log.warn("Business error: {}", errorCode.name());

        // Ghi nguyên nhân kỹ thuật của lỗi phía máy chủ.
        if (errorCode.getHttpStatus().is5xxServerError()) {
            log.error("Business service failure", ex);
        }

        ErrorResponse response = new ErrorResponse(
                errorCode.name(),
                ex.getMessage()
        );

        return ResponseEntity
                .status(errorCode.getHttpStatus())
                .body(response);
    }

    // =====================================================
    // 2. XỬ LÝ LỖI VALIDATION CỦA REQUEST BODY
    // =====================================================

    /**
     * Được gọi khi Request DTO có @Valid nhưng dữ liệu
     * vi phạm các annotation như NotNull, Positive, Size.
     *
     * Thu thập tên trường và thông báo lỗi tương ứng.
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidationException(
            MethodArgumentNotValidException ex
    ) {

        // LinkedHashMap giúp giữ thứ tự các lỗi được thêm vào.
        Map<String, String> details = new LinkedHashMap<>();

        // Thu thập lỗi của từng trường dữ liệu.
        ex.getBindingResult()
                .getFieldErrors()
                .forEach(fieldError -> details.putIfAbsent(
                        fieldError.getField(),
                        fieldError.getDefaultMessage()
                ));

        // Thu thập lỗi ở cấp đối tượng nếu có.
        ex.getBindingResult()
                .getGlobalErrors()
                .forEach(error -> details.putIfAbsent(
                        error.getObjectName(),
                        error.getDefaultMessage()
                ));

        ErrorCode errorCode = ErrorCode.VALIDATION_ERROR;

        ErrorResponse response = new ErrorResponse(
                errorCode.name(),
                errorCode.getMessage(),
                details
        );

        return ResponseEntity
                .status(errorCode.getHttpStatus())
                .body(response);
    }

    // =====================================================
    // 3. XỬ LÝ LỖI VALIDATION CỦA THAM SỐ
    // =====================================================

    /**
     * Xử lý lỗi Bean Validation tại các phương thức
     * hoặc tham số không thuộc Request Body.
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErrorResponse> handleConstraintViolation(
            ConstraintViolationException ex
    ) {

        Map<String, String> details = new LinkedHashMap<>();

        ex.getConstraintViolations().forEach(violation ->
                details.putIfAbsent(
                        violation.getPropertyPath().toString(),
                        violation.getMessage()
                )
        );

        ErrorCode errorCode = ErrorCode.VALIDATION_ERROR;

        ErrorResponse response = new ErrorResponse(
                errorCode.name(),
                errorCode.getMessage(),
                details
        );

        return ResponseEntity
                .status(errorCode.getHttpStatus())
                .body(response);
    }

    /**
     * Xử lý Validation tham số trực tiếp tại Controller
     * bằng cơ chế Method Validation của Spring MVC.
     */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ErrorResponse> handleMethodValidation(
            HandlerMethodValidationException ex
    ) {

        // Lỗi Validation giá trị trả về là lỗi Backend,
        // không phải lỗi dữ liệu do Client cung cấp.
        if (ex.isForReturnValue()) {
            log.error("Controller return value validation failed", ex);

            return buildResponse(
                    ErrorCode.INTERNAL_SERVER_ERROR
            );
        }

        return buildResponse(ErrorCode.VALIDATION_ERROR);
    }

    // =====================================================
    // 4. XỬ LÝ JSON SAI ĐỊNH DẠNG
    // =====================================================

    /**
     * Ví dụ:
     * - JSON thiếu dấu ngoặc.
     * - Truyền chữ vào trường số nguyên.
     * - Request Body không thể chuyển đổi thành DTO.
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleInvalidJson(
            HttpMessageNotReadableException ex
    ) {

        return buildResponse(ErrorCode.INVALID_REQUEST);
    }

    // =====================================================
    // 5. XỬ LÝ THAM SỐ API KHÔNG HỢP LỆ
    // =====================================================

    /**
     * Ví dụ:
     * - GET /api/v1/borrows/abc trong khi ID phải là số.
     * - Thiếu Request Parameter bắt buộc.
     */
    @ExceptionHandler({
            MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class
    })
    public ResponseEntity<ErrorResponse> handleInvalidParameter(
            Exception ex
    ) {

        return buildResponse(ErrorCode.INVALID_REQUEST);
    }

    // =====================================================
    // 6. XỬ LÝ API KHÔNG TỒN TẠI
    // =====================================================

    @ExceptionHandler({
            NoResourceFoundException.class,
            NoHandlerFoundException.class
    })
    public ResponseEntity<ErrorResponse> handleResourceNotFound(
            Exception ex
    ) {

        return buildResponse(ErrorCode.RESOURCE_NOT_FOUND);
    }

    // =====================================================
    // 7. XỬ LÝ PHƯƠNG THỨC HTTP KHÔNG ĐƯỢC HỖ TRỢ
    // =====================================================

    /**
     * Ví dụ: gửi DELETE đến API chỉ hỗ trợ GET.
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMethodNotAllowed(
            HttpRequestMethodNotSupportedException ex
    ) {

        ErrorCode errorCode = ErrorCode.METHOD_NOT_ALLOWED;

        return ResponseEntity
                .status(errorCode.getHttpStatus())
                .headers(ex.getHeaders())
                .body(new ErrorResponse(
                        errorCode.name(),
                        errorCode.getMessage()
                ));
    }

    // =====================================================
    // 8. XỬ LÝ CONTENT-TYPE KHÔNG HỢP LỆ
    // =====================================================

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleUnsupportedMediaType(
            HttpMediaTypeNotSupportedException ex
    ) {

        ErrorCode errorCode = ErrorCode.UNSUPPORTED_MEDIA_TYPE;

        return ResponseEntity
                .status(errorCode.getHttpStatus())
                .headers(ex.getHeaders())
                .body(new ErrorResponse(
                        errorCode.name(),
                        errorCode.getMessage()
                ));
    }

    // =====================================================
    // 9. XỬ LÝ XUNG ĐỘT DỮ LIỆU POSTGRESQL
    // =====================================================

    /**
     * Xử lý các trường hợp vi phạm ràng buộc dữ liệu
     * hoặc xung đột khi cập nhật đồng thời.
     *
     * Không trả thông báo SQL gốc cho Client.
     */
    @ExceptionHandler({
            DataIntegrityViolationException.class,
            OptimisticLockingFailureException.class
    })
    public ResponseEntity<ErrorResponse> handleDataConflict(
            Exception ex
    ) {

        log.error("Database conflict occurred", ex);

        return buildResponse(ErrorCode.DATA_CONFLICT);
    }

    // =====================================================
    // 10. XỬ LÝ LỖI KẾT NỐI CƠ SỞ DỮ LIỆU
    // =====================================================

    @ExceptionHandler(DataAccessResourceFailureException.class)
    public ResponseEntity<ErrorResponse> handleDatabaseUnavailable(
            DataAccessResourceFailureException ex
    ) {

        log.error("BorrowDB is unavailable", ex);

        return buildResponse(ErrorCode.SERVICE_UNAVAILABLE);
    }

    // =====================================================
    // 11. XỬ LÝ CÁC NGOẠI LỆ CHƯA ĐƯỢC ĐỊNH NGHĨA
    // =====================================================

    /**
     * Đây là bộ xử lý dự phòng.
     *
     * Nếu ngoại lệ không thuộc các nhóm phía trên,
     * hệ thống trả HTTP 500 với thông báo chung.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpectedException(
            Exception ex
    ) {

        // Ghi lỗi chi tiết tại Backend để lập trình viên kiểm tra.
        log.error("Unexpected error in Borrow Service", ex);

        // Không sử dụng ex.getMessage() để trả về Client,
        // vì thông báo gốc có thể chứa thông tin nội bộ.
        return buildResponse(ErrorCode.INTERNAL_SERVER_ERROR);
    }

    // =====================================================
    // 12. PHƯƠNG THỨC DÙNG CHUNG
    // =====================================================

    /**
     * Tạo HTTP Response từ ErrorCode.
     *
     * Giúp tránh lặp lại quá trình khởi tạo ErrorResponse
     * tại nhiều phương thức xử lý ngoại lệ.
     */
    private ResponseEntity<ErrorResponse> buildResponse(
            ErrorCode errorCode
    ) {

        ErrorResponse response = new ErrorResponse(
                errorCode.name(),
                errorCode.getMessage()
        );

        return ResponseEntity
                .status(errorCode.getHttpStatus())
                .body(response);
    }
}