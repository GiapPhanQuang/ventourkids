package com.ventourkids.features.parent.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ParentInvitationServiceEmailOnlyTest {

    @Test
    void recipientGroupKeyKeepsDifferentEmailsSeparateEvenWhenPhoneMayBeShared() {
        String firstParent = ParentInvitationService.recipientGroupKey("first.parent@example.com");
        String secondParent = ParentInvitationService.recipientGroupKey("second.parent@example.com");

        assertThat(firstParent).isNotEqualTo(secondParent);
        assertThat(firstParent).isEqualTo("E:first.parent@example.com");
    }
}
