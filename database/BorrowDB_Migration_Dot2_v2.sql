-- =====================================================================
-- LIBHUB - BORROW SERVICE
-- MIGRATION ĐỢT 2 - V2 (THAY THẾ BẢN ĐỀ XUẤT TRƯỚC, CHƯA CHẠY)
-- Nguồn: BorrowDB_PostgreSQL.sql phiên bản hiện tại, PostgreSQL.
--
-- Mục đích:
--  1. Lưu tham chiếu reservation của Book và giao dịch ví của User.
--  2. Lưu chính sách tại lúc tạo phiếu (không lấy lại giá/phạt khi trả).
--  3. Lưu tiến trình nghiệp vụ nhiều Service để retry có kiểm soát.
--  4. Hỗ trợ chống POST trùng bằng Idempotency-Key.
--  5. Lưu dữ liệu duyệt/từ chối/trả sách và quyết toán tiền phạt.
--  6. Hỗ trợ ba API nội bộ về tiền phạt cho Admin Service.
-- Chỉ dùng V2 nếu migration đợt 2 trước đó CHƯA được chạy.
-- Nếu đã chạy bản trước, dừng lại và yêu cầu migration chênh lệch.
--
-- Chỉ chạy MỘT LẦN vào BorrowDB sau khi duyệt phương án và sao lưu.
-- Dừng Borrow Service trước khi migrate. Không chạy lại script khởi tạo cũ.
-- Không DROP, DELETE, TRUNCATE hay sửa giá trị của các cột hiện hữu.
-- Các phiếu cũ là LEGACY; chưa có bằng chứng tồn kho/cọc thật.
-- Code đợt 2 cần từ chối thao tác ghi trên LEGACY cho đến khi đối soát.
-- Không lưu API key, JWT, mật khẩu hoặc dữ liệu bí mật trong bảng này.
-- =====================================================================

BEGIN;
SET LOCAL lock_timeout = '5s';

-- 1. Bổ sung thông tin phiếu mượn. Tên cột PascalCase giữ đúng quy ước cũ.
ALTER TABLE public."BorrowTickets"
    ADD COLUMN "ReservationId" INT,
    ADD COLUMN "BorrowReference" VARCHAR(100),
    ADD COLUMN "CreationState" VARCHAR(16) NOT NULL DEFAULT 'LEGACY',
    ADD COLUMN "CreateRequestKey" VARCHAR(100),
    ADD COLUMN "CreateRequestHash" CHAR(64),

    ADD COLUMN "MembershipTierApplied" VARCHAR(20),
    ADD COLUMN "BorrowDays" INT,
    ADD COLUMN "PackageVersion" INT,
    ADD COLUMN "OriginalDepositAmount" DECIMAL(12,2),
    ADD COLUMN "DepositDiscountPercent" DECIMAL(5,2),
    ADD COLUMN "OverdueFinePerDay" DECIMAL(12,2),

    -- Người xử lý lấy từ JWT, không lấy từ request body.
    ADD COLUMN "ApprovedBy" INT,
    ADD COLUMN "ApprovedAt" TIMESTAMP,
    ADD COLUMN "LibrarianNote" VARCHAR(250),
    ADD COLUMN "RejectedBy" INT,
    ADD COLUMN "RejectedAt" TIMESTAMP,
    ADD COLUMN "RejectReason" VARCHAR(250),
    ADD COLUMN "ReturnedBy" INT,
    ADD COLUMN "ReturnNote" VARCHAR(250),

    -- NULL = chưa quyết toán hoặc phiếu cũ chưa đối soát.
    -- Các giá trị phạt được chốt khi xác nhận trả thành công.
    ADD COLUMN "OverdueDays" INT,
    ADD COLUMN "OverdueFineAmount" DECIMAL(12,2),
    ADD COLUMN "DamageFeeAmount" DECIMAL(12,2),
    ADD COLUMN "RefundedAmount" DECIMAL(12,2),
    ADD COLUMN "FinePaidAmount" DECIMAL(12,2) NOT NULL DEFAULT 0.00;

-- Ràng buộc dành cho các cột mới, không thay đổi dữ liệu cũ.
ALTER TABLE public."BorrowTickets"
    ADD CONSTRAINT "CK_BorrowTickets_CreationState"
        CHECK ("CreationState" IN ('LEGACY','CREATING','READY','FAILED')),
    ADD CONSTRAINT "CK_BorrowTickets_ReservationId"
        CHECK ("ReservationId" IS NULL OR "ReservationId" > 0),
    ADD CONSTRAINT "CK_BorrowTickets_TierApplied"
        CHECK ("MembershipTierApplied" IS NULL OR "MembershipTierApplied" IN ('FREE','VIP')),
    ADD CONSTRAINT "CK_BorrowTickets_BorrowDays"
        CHECK ("BorrowDays" IS NULL OR "BorrowDays" > 0),
    ADD CONSTRAINT "CK_BorrowTickets_PackageVersion"
        CHECK ("PackageVersion" IS NULL OR "PackageVersion" >= 0),
    ADD CONSTRAINT "CK_BorrowTickets_OriginalDeposit"
        CHECK ("OriginalDepositAmount" IS NULL OR "OriginalDepositAmount" >= 0),
    ADD CONSTRAINT "CK_BorrowTickets_DepositDiscount"
        CHECK ("DepositDiscountPercent" IS NULL OR "DepositDiscountPercent" BETWEEN 0 AND 100),
    ADD CONSTRAINT "CK_BorrowTickets_OverdueFinePerDay"
        CHECK ("OverdueFinePerDay" IS NULL OR "OverdueFinePerDay" >= 0),
    ADD CONSTRAINT "CK_BorrowTickets_FinePaidAmount"
        CHECK ("FinePaidAmount" >= 0 AND
               ("CreationState" = 'LEGACY' OR "FinePaidAmount" <= "FineAmount")),
    ADD CONSTRAINT "CK_BorrowTickets_StaffIds"
        CHECK (("ApprovedBy" IS NULL OR "ApprovedBy" > 0)
            AND ("RejectedBy" IS NULL OR "RejectedBy" > 0)
            AND ("ReturnedBy" IS NULL OR "ReturnedBy" > 0)),
    ADD CONSTRAINT "CK_BorrowTickets_ApprovalAudit"
        CHECK (("ApprovedBy" IS NULL) = ("ApprovedAt" IS NULL)),
    ADD CONSTRAINT "CK_BorrowTickets_RejectionAudit"
        CHECK (("RejectedBy" IS NULL) = ("RejectedAt" IS NULL)),
    ADD CONSTRAINT "CK_BorrowTickets_FineComponents"
        CHECK (("OverdueDays" IS NULL OR "OverdueDays" >= 0)
            AND ("OverdueFineAmount" IS NULL OR "OverdueFineAmount" >= 0)
            AND ("DamageFeeAmount" IS NULL OR "DamageFeeAmount" >= 0)
            AND ("RefundedAmount" IS NULL OR "RefundedAmount" BETWEEN 0 AND "TotalDepositAmount")),
    ADD CONSTRAINT "CK_BorrowTickets_ReturnSettlement"
        CHECK ("CreationState" <> 'READY' OR "Status" <> 'RETURNED' OR (
            "ReturnDate" IS NOT NULL AND "ReturnedBy" IS NOT NULL
            AND "OverdueDays" IS NOT NULL AND "OverdueFineAmount" IS NOT NULL
            AND "DamageFeeAmount" IS NOT NULL AND "RefundedAmount" IS NOT NULL
            AND "FineAmount" = "OverdueFineAmount" + "DamageFeeAmount"
        )),
    ADD CONSTRAINT "CK_BorrowTickets_NewReference"
        CHECK ("CreationState" = 'LEGACY' OR (
            "BorrowReference" IS NOT NULL AND length(trim("BorrowReference")) > 0
            AND "CreateRequestKey" IS NOT NULL AND length(trim("CreateRequestKey")) > 0
            AND "CreateRequestHash" IS NOT NULL AND "CreateRequestHash" ~ '^[0-9a-f]{64}$'
        )),
    ADD CONSTRAINT "CK_BorrowTickets_ReadySnapshot"
        CHECK ("CreationState" <> 'READY' OR (
            "ReservationId" IS NOT NULL AND "MembershipTierApplied" IS NOT NULL
            AND "BorrowDays" IS NOT NULL AND "PackageVersion" IS NOT NULL
            AND "OriginalDepositAmount" IS NOT NULL AND "DepositDiscountPercent" IS NOT NULL
            AND "OverdueFinePerDay" IS NOT NULL
        ));

-- ReservationId thuộc BookDB nên KHÔNG có FK liên DB.
CREATE UNIQUE INDEX idx_borrowtickets_reservation_unique
    ON public."BorrowTickets" ("ReservationId")
    WHERE "ReservationId" IS NOT NULL;

CREATE UNIQUE INDEX idx_borrowtickets_reference_unique
    ON public."BorrowTickets" ("BorrowReference")
    WHERE "BorrowReference" IS NOT NULL;

-- Cùng một User + Idempotency-Key chỉ tạo tối đa một phiếu.
-- Nếu client không gửi key, backend sinh key riêng; không đảm bảo chống
-- gửi trùng giữa hai request không cùng key. Client nên luôn gửi key.
CREATE UNIQUE INDEX idx_borrowtickets_create_request_unique
    ON public."BorrowTickets" ("UserId","CreateRequestKey")
    WHERE "CreateRequestKey" IS NOT NULL;

CREATE INDEX idx_borrowtickets_user_state_status
    ON public."BorrowTickets" ("UserId","CreationState","Status");

-- Lịch phạt xác định dùng ReturnDate chứ không dùng CreatedAt.
-- Không lấy dự tính cho phiếu OVERDUE hoặc phiếu LEGACY chưa đối soát.
CREATE INDEX idx_borrowtickets_confirmed_fines
    ON public."BorrowTickets" ("ReturnDate","UserId")
    WHERE "CreationState" = 'READY' AND "Status" = 'RETURNED'
      AND "FineAmount" > 0;

-- 2. Chi tiết tình trạng trả từng đầu sách, không sửa dữ liệu cũ.
ALTER TABLE public."BorrowDetails"
    ADD COLUMN "BookTitleSnapshot" VARCHAR(500),
    ADD COLUMN "ReturnCondition" VARCHAR(20),
    ADD COLUMN "DamageFee" DECIMAL(12,2);

ALTER TABLE public."BorrowDetails"
    ADD CONSTRAINT "CK_BorrowDetails_ReturnCondition"
        CHECK ("ReturnCondition" IS NULL OR "ReturnCondition" IN ('GOOD','DAMAGED','LOST')),
    ADD CONSTRAINT "CK_BorrowDetails_DamageFee"
        CHECK ("DamageFee" IS NULL OR "DamageFee" >= 0),
    ADD CONSTRAINT "CK_BorrowDetails_GoodCondition"
        CHECK ("ReturnCondition" IS DISTINCT FROM 'GOOD'
            OR "DamageFee" IS NULL OR "DamageFee" = 0);

-- Quy ước quyết toán đợt 2 (do Service thực thi cùng một transaction):
-- FineAmount = OverdueFineAmount + tổng BorrowDetails.DamageFee.
-- FinePaidAmount ban đầu = min(FineAmount, TotalDepositAmount).
-- RefundedAmount = TotalDepositAmount - FinePaidAmount lúc quyết toán.
-- outstandingAmount = FineAmount - FinePaidAmount (tính lúc truy vấn).
-- Không tự trừ ví ngoài khoản cọc; chưa có API thu nợ bổ sung.
-- REJECTED: hoàn cọc đầy đủ, không tạo tiền phạt.
-- DAMAGED/LOST: chưa được ghi nhận thành công đến khi Book Service
-- có quy tắc xử lý tồn kho tương ứng; không tăng tồn kho sai.
-- Cột TIMESTAMP dùng cùng quy ước thời gian với schema hiện tại.
-- API chuyển thời điểm về ISO 8601 UTC; kỳ thống kê theo Asia/Ho_Chi_Minh.

-- 3. Nhật ký điều phối giao dịch liên dịch vụ (không ghi sổ ví ở BorrowDB).
CREATE TABLE public."BorrowOperations" (
    "Id" BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    "BorrowTicketId" INT NOT NULL,
    "OperationType" VARCHAR(16) NOT NULL,
    "OperationState" VARCHAR(20) NOT NULL DEFAULT 'RUNNING',
    "Phase" VARCHAR(40) NOT NULL,

    -- Lưu input cần replay đúng nguyên trạng, ví dụ version giữ kho,
    -- operationKey, requestId, amount và thời điểm trả đã được chốt.
    -- Chỉ lưu dữ liệu nghiệp vụ; không lưu thông tin xác thực.
    "Payload" JSONB NOT NULL DEFAULT '{}'::jsonb,

    "AttemptCount" INT NOT NULL DEFAULT 0,
    "LastErrorCode" VARCHAR(80),
    "NextRetryAt" TIMESTAMPTZ,
    "LeaseToken" UUID,
    "LeaseUntil" TIMESTAMPTZ,
    "CreatedAt" TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "UpdatedAt" TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT "FK_BorrowOperations_Ticket"
        FOREIGN KEY ("BorrowTicketId")
        REFERENCES public."BorrowTickets" ("Id")
        ON DELETE RESTRICT,
    CONSTRAINT "UQ_BorrowOperations_Ticket_Type"
        UNIQUE ("BorrowTicketId","OperationType"),
    CONSTRAINT "CK_BorrowOperations_Type"
        CHECK ("OperationType" IN ('CREATE','APPROVE','REJECT','RETURN')),
    CONSTRAINT "CK_BorrowOperations_State"
        CHECK ("OperationState" IN ('RUNNING','RETRY_REQUIRED','COMPLETED','FAILED')),
    CONSTRAINT "CK_BorrowOperations_Attempts"
        CHECK ("AttemptCount" >= 0),
    CONSTRAINT "CK_BorrowOperations_Payload"
        CHECK (jsonb_typeof("Payload") = 'object'),
    CONSTRAINT "CK_BorrowOperations_Lease"
        CHECK (("LeaseToken" IS NULL) = ("LeaseUntil" IS NULL))
);

-- Một phiếu chỉ được có một thao tác chưa kết thúc.
-- Ví dụ: không cho REJECT chạy song song với APPROVE đang giữ quyền xử lý.
CREATE UNIQUE INDEX idx_borrowoperations_single_inflight
    ON public."BorrowOperations" ("BorrowTicketId")
    WHERE "OperationState" IN ('RUNNING','RETRY_REQUIRED');

CREATE INDEX idx_borrowoperations_recovery
    ON public."BorrowOperations" ("OperationState","NextRetryAt","LeaseUntil");

-- Chỉ áp dụng trigger mới cho bảng Operations; giữ nguyên trigger hiện có của Tickets.
CREATE FUNCTION public.update_borrowoperations_updatedat()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    NEW."UpdatedAt" = CURRENT_TIMESTAMP;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_borrowoperations_updatedat
BEFORE UPDATE ON public."BorrowOperations"
FOR EACH ROW
EXECUTE FUNCTION public.update_borrowoperations_updatedat();

COMMIT;

-- 4. Truy vấn xác nhận (chỉ đọc).
SELECT "CreationState", COUNT(*) AS "TicketCount"
FROM public."BorrowTickets"
GROUP BY "CreationState";

SELECT COUNT(*) AS "DetailCount" FROM public."BorrowDetails";
SELECT COUNT(*) AS "OperationCount" FROM public."BorrowOperations";

-- Kết quả dự kiến: mọi phiếu cũ đều LEGACY; BorrowDetails không thay đổi;
-- OperationCount = 0 (chưa xử lý giao dịch mới).
ROLLBACK;