package com.ktbms.iam.domain;

import com.ktbms.iam.domain.policy.PasswordPolicy;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.*;

/**
 * IAM-TC-003 (domain layer): PasswordPolicy validation.
 */
@DisplayName("PasswordPolicyTest – Domain layer")
class PasswordPolicyTest {

    private final PasswordPolicy policy = new PasswordPolicy(8, true, true, true);

    @ParameterizedTest(name = "Weak password ''{0}'' must be rejected")
    @ValueSource(strings = {
        "short",
        "alllowercase1!",
        "ALLUPPERCASE!",
        "NoSpecial123"
    })
    @DisplayName("IAM-TC-003a: Weak passwords → PasswordPolicyViolationException")
    void weakPasswords_shouldBeRejected(String weak) {
        assertThatThrownBy(() -> policy.validate(weak))
            .isInstanceOf(PasswordPolicy.PasswordPolicyViolationException.class);
    }

    @ParameterizedTest(name = "Strong password ''{0}'' must be accepted")
    @ValueSource(strings = {
        "SecureP@ss1",
        "M0re$ecure!",
        "Th1s!sStr0ng"
    })
    @DisplayName("IAM-TC-003b: Strong passwords → no exception")
    void strongPasswords_shouldBeAccepted(String strong) {
        assertThatNoException().isThrownBy(() -> policy.validate(strong));
    }

    @Test
    @DisplayName("IAM-TC-003c: Null password → PasswordPolicyViolationException")
    void nullPassword_shouldBeRejected() {
        assertThatThrownBy(() -> policy.validate(null))
            .isInstanceOf(PasswordPolicy.PasswordPolicyViolationException.class);
    }
}
