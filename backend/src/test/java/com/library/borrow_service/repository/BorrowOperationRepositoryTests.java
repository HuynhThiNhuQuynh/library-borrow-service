/*
 * FILE: BorrowOperationRepositoryTests.java - Kiểm tra mapping V2 trực tiếp PostgreSQL.
 * Transaction test rollback dữ liệu; không gọi User/Book/Admin.
 */
package com.library.borrow_service.repository;

import com.library.borrow_service.entity.*;
import com.library.borrow_service.enums.*;
import com.library.borrow_service.security.JwtTestSupport;
import com.library.borrow_service.service.BorrowQueryService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class BorrowOperationRepositoryTests extends JwtTestSupport {
    @Autowired BorrowTicketRepository tickets;
    @Autowired BorrowDetailRepository details;
    @Autowired BorrowOperationRepository operations;
    @Autowired EntityManager em;
    @Autowired ObjectMapper mapper;

    @Test void v2RowsAndJsonbRoundTrip() {
        int userId = 1_987_654_321;
        long initialCopies = details.countOpenCopies(userId, BorrowQueryService.OPEN);

        var ticket = new BorrowTicket();
        ticket.setUserId(userId);
        ticket.setDueDate(LocalDateTime.now().plusDays(7));
        ticket.setCreationState(CreationState.CREATING);
        ticket.setBorrowReference("test-" + UUID.randomUUID());
        ticket.setCreateRequestKey(UUID.randomUUID().toString());
        ticket.setCreateRequestHash("a".repeat(64));
        ticket.setDepositStatus(DepositStatus.NONE);
        ticket = tickets.saveAndFlush(ticket);

        var detail = new BorrowDetail();
        detail.setBorrowTicket(ticket);
        detail.setBookId(1);
        detail.setQuantity(2);
        details.saveAndFlush(detail);

        var operation = new BorrowOperation();
        operation.setBorrowTicketId(ticket.getId());
        operation.setOperationType(OperationType.CREATE);
        operation.setPhase("RESERVE_STOCK");
        operation.setPayload("{\"requestId\":\"test-operation\",\"quantity\":2}");
        operation = operations.saveAndFlush(operation);
        Integer id = ticket.getId();
        Long operationId = operation.getId();
        em.clear();

        var loaded = operations.lockForStep(id, OperationType.CREATE).orElseThrow();
        assertEquals("test-operation",mapper.readTree(loaded.getPayload()).get("requestId").asText());
        Object jsonType = em.createNativeQuery(
                "select jsonb_typeof(\"Payload\") from public.\"BorrowOperations\" where \"Id\" = :id")
                .setParameter("id",operationId).getSingleResult();
        assertEquals("object",jsonType.toString());
        assertEquals(initialCopies+2,details.countOpenCopies(userId,BorrowQueryService.OPEN));
        var reloaded = tickets.findById(id).orElseThrow();
        assertEquals("a".repeat(64),reloaded.getCreateRequestHash());
        assertFalse(reloaded.isVisible());
        reloaded.setCreationState(CreationState.FAILED);
        reloaded.setStatus(BorrowStatus.REJECTED);
        loaded.setOperationState(OperationState.FAILED);
        em.flush();
        assertEquals(initialCopies,details.countOpenCopies(userId,BorrowQueryService.OPEN));
    }
}
