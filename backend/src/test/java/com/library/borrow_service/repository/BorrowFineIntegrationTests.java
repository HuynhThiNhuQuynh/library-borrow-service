/* FILE: BorrowFineIntegrationTests.java
 * Kiểm thử API, phân quyền và truy vấn PostgreSQL thật.
 * Mọi bản ghi test được rollback; không gọi ví, kho hay Admin thật.
 */
package com.library.borrow_service.repository;

import com.library.borrow_service.client.user.TokenIntrospectionClient;
import com.library.borrow_service.entity.BorrowTicket;
import com.library.borrow_service.enums.*;
import com.library.borrow_service.security.JwtTestSupport;
import com.library.borrow_service.service.BorrowFineService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import java.math.BigDecimal;
import java.time.*;
import java.util.Set;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "borrow.overdue.enabled=false", "borrow.create.recovery.enabled=false",
        "borrow.lifecycle.recovery.enabled=false"
})
@Transactional
class BorrowFineIntegrationTests extends JwtTestSupport {
    static final String LIST = "/api/v1/internal/borrows/fines";
    static final String STATS = "/api/v1/internal/stats/fines";
    static final String HEADER = "X-Internal-Api-Key";
    static final String ADMIN = "TEST_ONLY_ADMIN_SERVICE_KEY_1234567890";
    static final int USER = 1_986_543_210;
    static final LocalDate DAY = LocalDate.of(2091, 12, 31);
    @Autowired BorrowTicketRepository tickets;
    @Autowired BorrowFineService fines;
    @Autowired WebApplicationContext context;
    @MockitoBean TokenIntrospectionClient introspection;
    MockMvc mvc;

    @BeforeEach void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    // Snapshot READY đầy đủ và mã reservation độc nhất cho từng phiếu test.
    private BorrowTicket ready(LocalDateTime date, int fine, int collected) {
        var t = new BorrowTicket();
        t.setUserId(USER);
        t.setBorrowDate(date.minusDays(16));
        t.setDueDate(date.minusDays(2));
        t.setApprovedAt(date.minusDays(16));
        t.setApprovedBy(2);
        t.setCreationState(CreationState.READY);
        t.setReservationId(1_500_000_000 + java.util.concurrent.ThreadLocalRandom.current().nextInt(500_000_000));
        t.setBorrowReference("test-" + UUID.randomUUID());
        t.setCreateRequestKey(UUID.randomUUID().toString());
        t.setCreateRequestHash("a".repeat(64));
        t.setMembershipTierApplied(MembershipTier.FREE);
        t.setBorrowDays(14);
        t.setPackageVersion(1);
        t.setOriginalDepositAmount(BigDecimal.valueOf(collected));
        t.setDepositDiscountPercent(BigDecimal.ZERO);
        t.setOverdueFinePerDay(BigDecimal.valueOf(fine / 2));
        t.setTotalDepositAmount(BigDecimal.valueOf(collected));
        t.setReturnDate(date);
        t.setReturnedBy(2);
        t.setOverdueDays(fine == 0 ? 0 : 2);
        t.setOverdueFineAmount(BigDecimal.valueOf(fine));
        t.setDamageFeeAmount(BigDecimal.ZERO);
        t.setFineAmount(BigDecimal.valueOf(fine));
        t.setFinePaidAmount(BigDecimal.valueOf(collected));
        t.setRefundedAmount(BigDecimal.ZERO);
        t.setDepositStatus(collected > 0 ? DepositStatus.DEDUCTED : DepositStatus.NONE);
        t.setStatus(BorrowStatus.RETURNED);
        return tickets.saveAndFlush(t);
    }

    private BorrowTicket legacy(LocalDateTime returnDate) {
        var t = new BorrowTicket();
        t.setUserId(USER);
        t.setBorrowDate(returnDate.minusDays(15));
        t.setDueDate(returnDate.minusDays(1));
        t.setStatus(BorrowStatus.RETURNED);
        t.setReturnDate(returnDate);
        t.setFineAmount(BigDecimal.valueOf(99999));
        return tickets.saveAndFlush(t);
    }

    private String detailUrl(int id) { return "/api/v1/internal/borrows/" + id + "/fine"; }

    @Test void listFiltersAndPaginatesByVietnamReturnDate() throws Exception {
        var early = ready(DAY.atStartOfDay(), 10000, 10000);
        var late = ready(DAY.atTime(23,59,59), 20000, 10000);
        ready(DAY.plusDays(1).atStartOfDay(), 30000, 0);
        ready(DAY.atTime(12,0), 0, 0);
        legacy(DAY.atTime(13,0));
        mvc.perform(get(LIST).header(HEADER, ADMIN).param("from", DAY.toString())
                        .param("to", DAY.toString()).param("userId", String.valueOf(USER)).param("limit", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.messageCode").value("BORROW_FINE_LIST_SUCCESS"))
                .andExpect(jsonPath("$.data.totalItems").value(2))
                .andExpect(jsonPath("$.data.totalPages").value(2))
                .andExpect(jsonPath("$.data.items[0].ticketId").value(late.getId()))
                .andExpect(jsonPath("$.data.items[0].fineStatus").value("PARTIAL"))
                .andExpect(jsonPath("$.data.items[0].outstandingAmount").value(10000));
        var second = fines.list(InternalService.ADMIN, USER, DAY, DAY, 2, 1);
        assertEquals(early.getId(), second.items().get(0).ticketId());
        assertEquals(FineStatus.PAID, second.items().get(0).fineStatus());
        assertEquals(DAY.atStartOfDay().atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toInstant(),
                second.items().get(0).returnDate());
        assertTrue(fines.list(InternalService.ADMIN, USER, DAY, DAY, 3, 1).items().isEmpty());
    }

    @Test void reportsAggregateByDayWeekMonthAndYear() throws Exception {
        // Dùng kỳ test riêng, đo chênh lệch tổng trước và sau khi tạo dữ liệu.
        var from = DAY.minusDays(1);
        var to = DAY.plusDays(1);
        var before = fines.stats(InternalService.ADMIN, from, to, "YEAR").summary();
        ready(DAY.atTime(12,0),10000,10000);
        ready(DAY.plusDays(1).atStartOfDay(),20000,5000);
        ready(DAY.atTime(13,0),0,0);
        legacy(DAY.atTime(13,0));
        ready(from.minusDays(1).atTime(12,0),50000,0);
        for (String granularity : new String[]{"DAY","WEEK","MONTH","YEAR"}) {
            var report = fines.stats(InternalService.ADMIN, from, to, granularity);
            var sum = report.summary();
            assertEquals(before.totalFinedTickets() + 2, sum.totalFinedTickets());
            assertEquals(0,before.totalFineAmount().add(BigDecimal.valueOf(30000)).compareTo(sum.totalFineAmount()));
            assertEquals(0,before.totalFineCollected().add(BigDecimal.valueOf(15000)).compareTo(sum.totalFineCollected()));
            assertEquals(0,before.totalFineOutstanding().add(BigDecimal.valueOf(15000)).compareTo(sum.totalFineOutstanding()));
            assertEquals(0,sum.totalFineAmount().compareTo(report.breakdown().stream().map(p -> p.totalFineAmount())
                    .reduce(BigDecimal.ZERO,BigDecimal::add)));
        }
        var annual = fines.stats(InternalService.ADMIN, from, to, "YEAR");
        assertTrue(annual.breakdown().stream().anyMatch(p -> p.period().equals("2091")));
        assertTrue(annual.breakdown().stream().anyMatch(p -> p.period().equals("2092")));
        var weekly = fines.stats(InternalService.ADMIN, from, to, "WEEK");
        assertTrue(weekly.breakdown().stream().anyMatch(p -> p.period().equals(
                DAY.with(java.time.temporal.TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString())));
        mvc.perform(get(STATS).header(HEADER, ADMIN).param("from", from.toString())
                        .param("to", to.toString()).param("granularity", "MONTH"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messageCode").value("BORROW_FINE_STATS_SUCCESS"))
                .andExpect(jsonPath("$.data.granularity").value("MONTH"))
                .andExpect(jsonPath("$.data.summary.totalDamageFee").isNumber())
                .andExpect(jsonPath("$.data.breakdown[0].period").isString());
    }

    @Test void detailsForUnpaidAndNoFineAndLegacy() throws Exception {
        var unpaid = ready(DAY.atTime(12,0),5000,0);
        var free = ready(DAY.atTime(13,0),0,0);
        var old = legacy(DAY.atTime(14,0));
        mvc.perform(get(detailUrl(unpaid.getId())).header(HEADER, ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messageCode").value("BORROW_FINE_GET_SUCCESS"))
                .andExpect(jsonPath("$.data.fineStatus").value("UNPAID"))
                .andExpect(jsonPath("$.data.outstandingAmount").value(5000))
                .andExpect(jsonPath("$.data.refundedAmount").value(0))
                .andExpect(jsonPath("$.data.dueDate").isString());
        mvc.perform(get(detailUrl(free.getId())).header(HEADER, ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fineStatus").value("NONE"))
                .andExpect(jsonPath("$.data.fineAmount").value(0));
        mvc.perform(get(detailUrl(old.getId())).header(HEADER, ADMIN))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.messageCode").value("INVALID_BORROW_STATUS"));
        assertFalse(tickets.existsById(Integer.MAX_VALUE));
        mvc.perform(get(detailUrl(Integer.MAX_VALUE)).header(HEADER, ADMIN))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.messageCode").value("BORROW_TICKET_NOT_FOUND"));
    }

    @Test void overdueUpdateDoesNotAlterReturnedLegacyOrFutureTickets() {
        LocalDateTime cutoff = LocalDateTime.of(2091,12,30,0,0);
        var overdue = ready(cutoff,0,0);
        overdue.setStatus(BorrowStatus.APPROVED);
        overdue.setReturnDate(null);
        overdue.setReturnedBy(null);
        overdue.setDueDate(cutoff.minusDays(1));
        tickets.saveAndFlush(overdue);
        var future = ready(cutoff,0,0);
        future.setStatus(BorrowStatus.APPROVED);
        future.setReturnDate(null);
        future.setReturnedBy(null);
        future.setDueDate(cutoff.plusDays(1));
        tickets.saveAndFlush(future);
        var returned = ready(cutoff,10000,5000);
        var legacy = legacy(cutoff);
        legacy.setStatus(BorrowStatus.APPROVED);
        legacy.setReturnDate(null);
        tickets.saveAndFlush(legacy);

        tickets.markOverdue(BorrowStatus.APPROVED, BorrowStatus.OVERDUE, cutoff);
        assertEquals(BorrowStatus.OVERDUE, tickets.findById(overdue.getId()).orElseThrow().getStatus());
        assertEquals(BorrowStatus.APPROVED, tickets.findById(future.getId()).orElseThrow().getStatus());
        assertEquals(BorrowStatus.RETURNED, tickets.findById(returned.getId()).orElseThrow().getStatus());
        assertEquals(BorrowStatus.APPROVED, tickets.findById(legacy.getId()).orElseThrow().getStatus());
    }

    @Test void rejectsInvalidParameters() throws Exception {
        mvc.perform(get(LIST).header(HEADER, ADMIN).param("page", "0"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(LIST).header(HEADER, ADMIN).param("limit", "101"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(LIST).header(HEADER, ADMIN).param("userId", "0"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(LIST).header(HEADER, ADMIN).param("from", "2091-02-30"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(STATS).header(HEADER, ADMIN).param("from", "2092-01-02")
                .param("to", "2092-01-01").param("granularity","DAY"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(STATS).header(HEADER, ADMIN).param("from", "2092-01-01")
                .param("to", "2092-01-02").param("granularity","HOUR"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(STATS).header(HEADER, ADMIN))
                .andExpect(status().isBadRequest());
    }

    @Test void onlyInternalAdminMayCallAllThreeEndpoints() throws Exception {
        String token = sign(tokenBuilder());
        when(introspection.getActiveRoles(token,"3",SID)).thenReturn(Set.of(UserRole.ADMIN));
        for (String url : new String[]{LIST, STATS, detailUrl(1)}) {
            mvc.perform(get(url)).andExpect(status().isUnauthorized());
            mvc.perform(get(url).header(HEADER,"bad-key")).andExpect(status().isUnauthorized());
            mvc.perform(get(url).header(HEADER,"TEST_ONLY_BOOK_SERVICE_KEY_1234567890"))
                    .andExpect(status().isForbidden());
            mvc.perform(get(url).header(HEADER,"TEST_ONLY_USER_SERVICE_KEY_1234567890"))
                    .andExpect(status().isForbidden());
            mvc.perform(get(url).header("Authorization","Bearer " + token))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(post(LIST).header(HEADER,ADMIN)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/internal/borrows/unknown").header(HEADER,ADMIN))
                .andExpect(status().isForbidden());
    }
}
