package com.ventourkids.features.identity.repository;

import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.AccountStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/**
 * Repository interface for managing Account entities.
 */
public interface AccountRepository extends JpaRepository<Account, UUID>, JpaSpecificationExecutor<Account> {
    long countByStatus(AccountStatus status);

    /**
     * Checks if an account with the specified phone number exists.
     *
     * @param phoneNumber the phone number to check
     * @return true if an account with the given phone number exists, false
     *         otherwise
     */
    boolean existsByPhoneNumber(String phoneNumber);

    /**
     * Checks if an account with the specified email exists (case-insensitive).
     *
     * @param email the email to check
     * @return true if an account with the given email exists, false otherwise
     */
    boolean existsByEmailIgnoreCase(String email);

    /**
     * Finds an account by its phone number.
     *
     * @param phoneNumber the phone number to search for
     * @return an Optional containing the found account, or empty if not found
     */
    Optional<Account> findByPhoneNumber(String phoneNumber);

    /**
     * Finds an account by its email (case-insensitive).
     *
     * @param email the email to search for
     * @return an Optional containing the found account, or empty if not found
     */
    Optional<Account> findByEmailIgnoreCase(String email);
}
