package com.ventourkids.features.identity.repository;

import com.ventourkids.features.identity.entity.Account;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

/**
 * Repository interface for managing Account entities.
 */
public interface AccountRepository extends JpaRepository<Account, UUID> {
    /**
     * Checks if an account with the specified phone number exists.
     *
     * @param phoneNumber the phone number to check
     * @return true if an account with the given phone number exists, false
     *         otherwise
     */
    boolean existsByPhoneNumber(String phoneNumber);

    boolean existsByEmailIgnoreCase(String email);

    Optional<Account> findByPhoneNumber(String phoneNumber);

    Optional<Account> findByEmailIgnoreCase(String email);
}
