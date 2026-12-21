/*
 * FILE: AdminServiceClientTests.java
 * VAI TRÒ: Kiểm thử PackageDto thực tế, envelope và chính sách sai.
 */
package com.library.borrow_service.client.admin;
import com.library.borrow_service.enums.*;
import com.library.borrow_service.exception.BusinessException;
import org.junit.jupiter.api.*;
import org.springframework.http.*;
import org.springframework.http.*;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class AdminServiceClientTests {
    private MockRestServiceServer server;
    private AdminServiceClient client;
    @BeforeEach void setup() {
        var b = RestClient.builder().baseUrl("http://localhost:15004");
        server = MockRestServiceServer.bindTo(b).build();
        client = new AdminServiceClient(b.build());
    }
    @AfterEach void verify() { server.verify(); }
    private void reply(String data) {
        server.expect(requestTo("http://localhost:15004/api/v1/admin/packages/VIP"))
                .andExpect(method(HttpMethod.GET)).andRespond(withSuccess(data, MediaType.APPLICATION_JSON));
    }
    @Test void validPackage() {
        reply("""
          {"success":true,"data":{"id":2,"membershipTier":"VIP","maxBorrowBooks":10,
          "maxBorrowDays":30,"depositDiscountPercent":20,"overdueFinePerDay":5000,"version":1,"packageName":"VIP"}}
          """);
        var p=client.getPackage(MembershipTier.VIP);
        assertEquals(10,p.maxBorrowBooks());
        assertEquals(30,p.maxBorrowDays());
    }
    @Test void rejectsInvalidData() {
        reply("{\"success\":true,\"data\":{\"membershipTier\":\"FREE\"}}");
        assertEquals(ErrorCode.SERVICE_UNAVAILABLE,assertThrows(BusinessException.class,
            ()->client.getPackage(MembershipTier.VIP)).getErrorCode());
    }
}
