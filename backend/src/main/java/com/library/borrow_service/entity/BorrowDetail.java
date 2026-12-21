/* FILE: BorrowDetail.java - Ánh xạ chi tiết sách và tình trạng trả. */
package com.library.borrow_service.entity;

import jakarta.persistence.*;
import com.library.borrow_service.enums.ReturnCondition;

import java.math.BigDecimal;

@Entity
@Table(name = "BorrowDetails")
public class BorrowDetail {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "Id")
    private Integer id;

    // Khóa ngoại nội bộ liên kết với BorrowTickets
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "BorrowTicketId", nullable = false)
    private BorrowTicket borrowTicket;

    // ID tham chiếu sang Book Service, không tạo khóa ngoại
    @Column(name = "BookId", nullable = false)
    private Integer bookId;

    @Column(name = "Quantity", nullable = false)
    private Integer quantity = 1;

    @Column(name = "UnitRentalPrice", nullable = false,
            precision = 10, scale = 2)
    private BigDecimal unitRentalPrice = BigDecimal.ZERO;

    @Column(name = "UnitDepositPrice", nullable = false,
            precision = 12, scale = 2)
    private BigDecimal unitDepositPrice = BigDecimal.ZERO;

    @Column(name = "BookTitleSnapshot", length = 500)
    private String bookTitleSnapshot;

    @Enumerated(EnumType.STRING)
    @Column(name = "ReturnCondition", length = 20)
    private ReturnCondition returnCondition;

    @Column(name = "DamageFee", precision = 12, scale = 2)
    private BigDecimal damageFee;

    public BorrowDetail() {
    }

    // Getter và Setter
    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public BorrowTicket getBorrowTicket() {
        return borrowTicket;
    }

    public void setBorrowTicket(BorrowTicket borrowTicket) {
        this.borrowTicket = borrowTicket;
    }

    public Integer getBookId() {
        return bookId;
    }

    public void setBookId(Integer bookId) {
        this.bookId = bookId;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public void setQuantity(Integer quantity) {
        this.quantity = quantity;
    }

    public BigDecimal getUnitRentalPrice() {
        return unitRentalPrice;
    }

    public void setUnitRentalPrice(BigDecimal unitRentalPrice) {
        this.unitRentalPrice = unitRentalPrice;
    }

    public BigDecimal getUnitDepositPrice() {
        return unitDepositPrice;
    }

    public void setUnitDepositPrice(BigDecimal unitDepositPrice) {
        this.unitDepositPrice = unitDepositPrice;
    }
    public String getBookTitleSnapshot() { return bookTitleSnapshot; }
    public void setBookTitleSnapshot(String bookTitleSnapshot) { this.bookTitleSnapshot = bookTitleSnapshot; }

    public ReturnCondition getReturnCondition() { return returnCondition; }
    public void setReturnCondition(ReturnCondition returnCondition) { this.returnCondition = returnCondition; }

    public BigDecimal getDamageFee() { return damageFee; }
    public void setDamageFee(BigDecimal damageFee) { this.damageFee = damageFee; }

}
