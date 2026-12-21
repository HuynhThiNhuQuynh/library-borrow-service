/*
 * FILE: AdminServiceClient.java
 * VAI TRÒ: Đọc chính sách FREE/VIP từ Admin theo hợp đồng PackageDto.
 * API Key được gắn tại RestClientConfig; không lưu cứng chính sách.
 */
package com.library.borrow_service.client.admin;

import com.library.borrow_service.client.ExternalApiResponse;
import com.library.borrow_service.enums.ErrorCode;
import com.library.borrow_service.enums.MembershipTier;
import com.library.borrow_service.exception.BusinessException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import java.math.BigDecimal;

@Component
public class AdminServiceClient {
    private final RestClient client;
    public AdminServiceClient(@Qualifier("adminRestClient") RestClient client) {
        this.client = client;
    }
    public MembershipPackageResponse getPackage(MembershipTier tier) {
        if (tier == null) throw new BusinessException(ErrorCode.INVALID_REQUEST);
        try {
            var response = client.get().uri("/api/v1/admin/packages/{membershipTier}", tier.name())
                    .retrieve().body(new ParameterizedTypeReference<ExternalApiResponse<MembershipPackageResponse>>() {});
            if (response == null || !Boolean.TRUE.equals(response.success()) || response.data() == null)
                throw unavailable();
            var p = response.data();
            if (p.membershipTier() != tier || p.id() == null || p.id() <= 0
                    || p.maxBorrowBooks() == null || p.maxBorrowBooks() < 0
                    || p.maxBorrowDays() == null || p.maxBorrowDays() < 0
                    || p.depositDiscountPercent() == null || p.depositDiscountPercent().signum() < 0
                    || p.depositDiscountPercent().compareTo(BigDecimal.valueOf(100)) > 0
                    || p.overdueFinePerDay() == null || p.overdueFinePerDay().signum() < 0
                    || p.version() == null || p.version() < 0) throw unavailable();
            return p;
        } catch (RestClientException ex) {
            throw unavailable();
        }
    }
    private BusinessException unavailable() { return new BusinessException(ErrorCode.SERVICE_UNAVAILABLE); }
}
