package com.ventourkids.features.notification.service;

import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.integration.email.EmailClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Sends decision-milestone emails to accounts that have an address.
 * Skips blank emails and optionally the actor who just performed the action.
 */
@Component
public class LifecycleEmailDispatcher {

    private static final Logger log = LoggerFactory.getLogger(LifecycleEmailDispatcher.class);

    private final EmailClient emailClient;
    private final AccountRepository accountRepository;

    public LifecycleEmailDispatcher(EmailClient emailClient, AccountRepository accountRepository) {
        this.emailClient = emailClient;
        this.accountRepository = accountRepository;
    }

    public void send(
            Collection<UUID> accountIds,
            UUID skipActorAccountId,
            String subject,
            String heading,
            String body) {
        if (accountIds == null || accountIds.isEmpty()) {
            return;
        }
        LinkedHashSet<UUID> targets = new LinkedHashSet<>(accountIds);
        targets.remove(null);
        if (skipActorAccountId != null) {
            targets.remove(skipActorAccountId);
        }
        if (targets.isEmpty()) {
            return;
        }
        for (Account account : accountRepository.findAllById(targets)) {
            if (account == null || account.getId() == null) {
                continue;
            }
            if (!StringUtils.hasText(account.getEmail())) {
                log.info("[LifecycleEmail] Account {} has no email — skip ({})",
                        account.getId(), heading);
                continue;
            }
            try {
                emailClient.sendLifecycleNotice(
                        account.getEmail().trim(), subject, heading, body);
            } catch (Exception ex) {
                log.warn("[LifecycleEmail] Failed to email account {} ({}): {}",
                        account.getId(), heading, ex.getMessage());
            }
        }
    }

    public void sendOne(
            UUID accountId,
            UUID skipActorAccountId,
            String subject,
            String heading,
            String body) {
        if (accountId == null) {
            return;
        }
        send(Set.of(accountId), skipActorAccountId, subject, heading, body);
    }
}
