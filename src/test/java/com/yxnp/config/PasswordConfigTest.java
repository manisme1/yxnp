package com.yxnp.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class PasswordConfigTest {

    @Test
    void passwordEncoderBeanIsBcryptAndVerifiesPasswords() {
        PasswordEncoder passwordEncoder = new PasswordConfig().passwordEncoder();
        String rawPassword = "Password#123";
        String encoded = passwordEncoder.encode(rawPassword);

        assertThat(passwordEncoder).isInstanceOf(BCryptPasswordEncoder.class);
        assertThat(passwordEncoder.matches(rawPassword, encoded)).isTrue();
        assertThat(passwordEncoder.matches("Wrong#456", encoded)).isFalse();
        assertThat(encoded).startsWith("$2a$10$");
    }
}
