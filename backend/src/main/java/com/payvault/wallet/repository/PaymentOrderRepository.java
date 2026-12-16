package com.payvault.wallet.repository;

import com.payvault.wallet.entity.PaymentOrder;
import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentOrderRepository extends JpaRepository<PaymentOrder, Long> {

    Optional<PaymentOrder> findByOrderId(String orderId);

    // SELECT ... FOR UPDATE: two webhook deliveries for one order are processed one after the other
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from PaymentOrder o where o.orderId = :orderId")
    Optional<PaymentOrder> findByOrderIdForUpdate(@Param("orderId") String orderId);

    // Money paid, plus money in orders that are still open, within the window (null if none)
    @Query("""
            select sum(o.amount) from PaymentOrder o
            where o.wallet.id = :walletId
              and o.createdAt >= :since
              and (o.status = com.payvault.wallet.entity.PaymentOrderStatus.PAID
                   or (o.status = com.payvault.wallet.entity.PaymentOrderStatus.CREATED
                       and o.expiresAt > :now))
            """)
    BigDecimal sumCommitted(@Param("walletId") Long walletId,
                            @Param("since") LocalDateTime since,
                            @Param("now") LocalDateTime now);
}