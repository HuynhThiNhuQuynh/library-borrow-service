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

import com.library.borrow_service.dto.response.ApiResponse;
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

import com.library.borrow_service.dto.response.ValidationError;
import com.library.borrow_service.dto.response.ValidationErrorData;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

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
         * Xử lý ngoại lệ nghiệp vụ và trả về JSON
         * theo cấu trúc chung của LibHub.
         *
         * @param ex Ngoại lệ nghiệp vụ phát sinh.
         * @return HTTP Response tương ứng với ErrorCode.
         */
        @ExceptionHandler(BusinessException.class)
        public ResponseEntity<ApiResponse<?>> handleBusinessException(
                BusinessException ex
        ) {
        ErrorCode errorCode = ex.getErrorCode();

        log.warn("Business error: {}", errorCode.name());

        // Không trả thông báo kỹ thuật của lỗi 5xx cho Client.
        String message = ex.getMessage();

        if (errorCode.getHttpStatus().is5xxServerError()) {
                log.error("Business service failure", ex);
                message = errorCode.getMessage();
        }

        return ResponseEntity
                .status(errorCode.getHttpStatus())
                .body(ApiResponse.failure(
                        errorCode,
                        message,
                        null
                ));
        }
    // =====================================================
    // 2. XỬ LÝ LỖI VALIDATION CỦA REQUEST BODY
    // =====================================================
        /**
         * Xử lý lỗi Validation của Request Body.
         *
         * Thu thập tất cả lỗi thay vì chỉ giữ một lỗi
         * trên mỗi trường dữ liệu.
         */
        @ExceptionHandler(MethodArgumentNotValidException.class)
        public ResponseEntity<ApiResponse<?>> handleValidationException(
                MethodArgumentNotValidException ex
        ) {
        List<ValidationError> errors = new ArrayList<>();

        // Thu thập lỗi tại từng trường của Request DTO.
        ex.getBindingResult()
                .getFieldErrors()
                .forEach(error -> errors.add(
                        new ValidationError(
                                error.getField(),
                                normalizeValidationCode(error.getCode())
                        )
                ));

        // Thu thập lỗi ở cấp đối tượng.
        ex.getBindingResult()
                .getGlobalErrors()
                .forEach(error -> errors.add(
                        new ValidationError(
                                error.getObjectName(),
                                normalizeValidationCode(error.getCode())
                        )
                ));

        return buildValidationResponse(errors);
        }

        /**
         * Xử lý lỗi Bean Validation tại tham số
         * hoặc phương thức.
         */
        @ExceptionHandler(ConstraintViolationException.class)
        public ResponseEntity<ApiResponse<?>> handleConstraintViolation(
                ConstraintViolationException ex
        ) {
        List<ValidationError> errors = new ArrayList<>();

        ex.getConstraintViolations().forEach(violation -> {

                // Lấy tên annotation, ví dụ Positive hoặc NotNull.
                String constraintName = violation
                        .getConstraintDescriptor()
                        .getAnnotation()
                        .annotationType()
                        .getSimpleName();

                errors.add(new ValidationError(
                        violation.getPropertyPath().toString(),
                        normalizeValidationCode(constraintName)
                ));
        });

        return buildValidationResponse(errors);
        }

        /**
         * Xử lý Validation tham số trực tiếp
         * tại Spring MVC Controller.
         */
        @ExceptionHandler(HandlerMethodValidationException.class)
        public ResponseEntity<ApiResponse<?>> handleMethodValidation(
                HandlerMethodValidationException ex
        ) {
        // Lỗi giá trị trả về thuộc trách nhiệm Backend.
        if (ex.isForReturnValue()) {
                log.error("Controller return value validation failed", ex);

                return buildResponse(
                        ErrorCode.INTERNAL_SERVER_ERROR
                );
        }

        List<ValidationError> errors = new ArrayList<>();

        ex.getParameterValidationResults().forEach(result -> {

                String parameterName = result
                        .getMethodParameter()
                        .getParameterName();

                // Dùng tên dự phòng nếu không đọc được tên tham số.
                final String field = parameterName != null
                        ? parameterName
                        : "arg" + result.getMethodParameter()
                                        .getParameterIndex();

                result.getResolvableErrors().forEach(error -> {

                String[] codes = error.getCodes();

                String code = codes != null && codes.length > 0
                        ? codes[codes.length - 1]
                        : null;

                errors.add(new ValidationError(
                        field,
                        normalizeValidationCode(code)
                ));
                });
        });

        return buildValidationResponse(errors);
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
    public ResponseEntity<ApiResponse<?>> handleInvalidJson(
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
    public ResponseEntity<ApiResponse<?>> handleInvalidParameter(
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
    public ResponseEntity<ApiResponse<?>> handleResourceNotFound(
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
        public ResponseEntity<ApiResponse<?>> handleMethodNotAllowed(
                HttpRequestMethodNotSupportedException ex
        ) {
        ErrorCode errorCode = ErrorCode.METHOD_NOT_ALLOWED;

        return ResponseEntity
                .status(errorCode.getHttpStatus())
                .headers(ex.getHeaders())
                .body(ApiResponse.failure(errorCode, null));
        }

    // =====================================================
    // 8. XỬ LÝ CONTENT-TYPE KHÔNG HỢP LỆ
    // =====================================================

        @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
        public ResponseEntity<ApiResponse<?>> handleUnsupportedMediaType(
                HttpMediaTypeNotSupportedException ex
        ) {
        ErrorCode errorCode = ErrorCode.UNSUPPORTED_MEDIA_TYPE;

        return ResponseEntity
                .status(errorCode.getHttpStatus())
                .headers(ex.getHeaders())
                .body(ApiResponse.failure(errorCode, null));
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
    public ResponseEntity<ApiResponse<?>> handleDataConflict(
            Exception ex
    ) {

        log.error("Database conflict occurred", ex);

        return buildResponse(ErrorCode.DATA_CONFLICT);
    }

    // =====================================================
    // 10. XỬ LÝ LỖI KẾT NỐI CƠ SỞ DỮ LIỆU
    // =====================================================

    @ExceptionHandler(DataAccessResourceFailureException.class)
    public ResponseEntity<ApiResponse<?>> handleDatabaseUnavailable(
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
    public ResponseEntity<ApiResponse<?>> handleUnexpectedException(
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
         * Tạo HTTP Response lỗi thông thường.
         *
         * @param errorCode Mã lỗi cần trả về.
         * @return JSON Response với data = null.
         */
        private ResponseEntity<ApiResponse<?>> buildResponse(
                ErrorCode errorCode
        ) {
        return ResponseEntity
                .status(errorCode.getHttpStatus())
                .body(ApiResponse.failure(errorCode, null));
        }

        /**
         * Chuẩn hóa tên ràng buộc thành mã Validation.
         *
         * Ví dụ:
         * - NotNull  -> NOT_NULL
         * - NotEmpty -> NOT_EMPTY
         * - Positive -> POSITIVE
         * - Size     -> SIZE
         *
         * @param code Tên ràng buộc do Spring cung cấp.
         * @return Mã lỗi đã được chuẩn hóa.
         */
        private String normalizeValidationCode(String code) {

        if (code == null || code.isBlank()) {
                return "INVALID";
        }

        return code
                .replaceAll("([a-z0-9])([A-Z])", "$1_$2")
                .toUpperCase(Locale.ROOT);
        }

        /**
         * Đóng gói danh sách lỗi vào data.errors.
         *
         * @param errors Danh sách lỗi Validation.
         * @return HTTP 400 với JSON Response thống nhất.
         */
        private ResponseEntity<ApiResponse<?>> buildValidationResponse(
                List<ValidationError> errors
        ) {
        return ResponseEntity
                .status(ErrorCode.VALIDATION_ERROR.getHttpStatus())
                .body(ApiResponse.failure(
                        ErrorCode.VALIDATION_ERROR,
                        new ValidationErrorData(errors)
                ));
        }

}