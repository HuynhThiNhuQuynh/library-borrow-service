/*
 * FILE: BookServiceClientTests.java
 * VAI TRÒ: Kiểm thử GET, reserve, release, BORROW/RETURN và lỗi kho.
 */
package com.library.borrow_service.client.book;
import com.library.borrow_service.enums.ErrorCode;
import com.library.borrow_service.exception.BusinessException;
import org.junit.jupiter.api.*;
import org.springframework.http.*;
import org.springframework.http.*;
import org.springframework.http.MediaType;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import java.util.List;
import static com.library.borrow_service.client.book.BookStockContracts.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class BookServiceClientTests {
    private static final String BOOKS="http://localhost:15002/api/v1/books";
    private MockRestServiceServer server;
    private BookServiceClient client;
    @BeforeEach void setup() {
        var b=RestClient.builder().baseUrl("http://localhost:15002");
        server=MockRestServiceServer.bindTo(b).build();
        client=new BookServiceClient(b.build());
    }
    @AfterEach void verify(){server.verify();}
    @Test void bookInfo(){
        server.expect(requestTo(BOOKS+"/7")).andExpect(method(HttpMethod.GET))
            .andRespond(withSuccess("""
              {"success":true,"data":{"id":7,"title":"Test","status":"ACTIVE","availableToBorrow":3,
              "version":1,"rentalPrice":2000,"depositPrice":50000}}
              """,MediaType.APPLICATION_JSON));
        assertEquals(3,client.getBook(7).availableToBorrow());
    }
    @Test void reserve(){
        server.expect(requestTo(BOOKS+"/reserve-stock")).andExpect(method(HttpMethod.POST))
            .andExpect(jsonPath("$.requestId").value("borrow-42"))
            .andExpect(jsonPath("$.items[0].version").value(1))
            .andRespond(withSuccess("""
              {"success":true,"data":{"reservationId":6,"status":"HELD","expiresAt":null,
              "items":[{"bookId":7,"quantity":2,"rentalPrice":2000,"depositPrice":50000,"version":2}]}}
              """,MediaType.APPLICATION_JSON));
        assertEquals(6,client.reserveStock(new ReserveRequest("borrow-42",3,List.of(new ReserveItem(7,2,1L)))).reservationId());
    }
    @Test void release(){
        server.expect(requestTo(BOOKS+"/release-stock")).andExpect(method(HttpMethod.POST))
            .andExpect(jsonPath("$.reservationId").value(6))
            .andRespond(withSuccess("""
              {"success":true,"data":{"reservationId":6,"status":"RELEASED","items":[{"bookId":7,"releasedQuantity":2}]}}
              """,MediaType.APPLICATION_JSON));
        assertEquals("RELEASED",client.releaseStock(new ReleaseRequest(6,"BORROW_REJECTED")).status());
    }
    @Test void borrowStock(){
        server.expect(requestTo(BOOKS+"/stock")).andExpect(method(HttpMethod.PATCH))
            .andExpect(jsonPath("$.referenceId").value(42)).andExpect(jsonPath("$.transactionType").value("BORROW"))
            .andRespond(withSuccess("""
              {"success":true,"data":{"referenceId":42,"transactionType":"BORROW","reservationId":6,
              "status":"COMMITTED","items":[{"bookId":7,"changeQuantity":-2,"availableQuantity":1,"version":3}]}}
              """,MediaType.APPLICATION_JSON));
        assertEquals("COMMITTED",client.applyStock(new ApplyRequest(42,TransactionType.BORROW,6,List.of(new StockItem(7,2)),null)).status());
    }
    @Test void returnStock(){
        server.expect(requestTo(BOOKS+"/stock")).andExpect(method(HttpMethod.PATCH))
            .andExpect(jsonPath("$.reservationId").doesNotHaveJsonPath())
            .andExpect(jsonPath("$.transactionType").value("RETURN"))
            .andRespond(withSuccess("""
              {"success":true,"data":{"referenceId":42,"transactionType":"RETURN","status":"RETURNED",
              "items":[{"bookId":7,"changeQuantity":2,"availableQuantity":3,"version":4}]}}
              """,MediaType.APPLICATION_JSON));
        assertEquals("RETURNED",client.applyStock(new ApplyRequest(42,TransactionType.RETURN,null,List.of(new StockItem(7,2)),null)).status());
    }
    @Test void stockConflict(){
        server.expect(requestTo(BOOKS+"/reserve-stock")).andRespond(withStatus(HttpStatus.CONFLICT));
        assertEquals(ErrorCode.INSUFFICIENT_STOCK,assertThrows(BusinessException.class,
            ()->client.reserveStock(new ReserveRequest("borrow-42",3,List.of(new ReserveItem(7,2,1L))))).getErrorCode());
    }
    @Test void bookMissing(){
        server.expect(requestTo(BOOKS+"/7")).andRespond(withStatus(HttpStatus.NOT_FOUND));
        assertEquals(ErrorCode.BOOK_NOT_FOUND,assertThrows(BusinessException.class,()->client.getBook(7)).getErrorCode());
    }
}
