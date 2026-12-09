package com.payvault.wallet.repository;

import com.payvault.wallet.entity.WalletTransaction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WalletTransactionRepository extends JpaRepository<WalletTransaction, Long> {

    // "join fetch" loads wallets and users in the same query: no N+1 problem
    @Query(value = """
            select t from WalletTransaction t
            left join fetch t.fromWallet fw left join fetch fw.user
            left join fetch t.toWallet tw left join fetch tw.user
            where fw.id = :walletId or tw.id = :walletId
            order by t.createdAt desc, t.id desc
            """,
            countQuery = """
            select count(t) from WalletTransaction t
            where t.fromWallet.id = :walletId or t.toWallet.id = :walletId
            """)
    Page<WalletTransaction> findHistory(@Param("walletId") Long walletId, Pageable pageable);
}