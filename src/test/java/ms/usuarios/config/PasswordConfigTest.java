package ms.usuarios.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

class PasswordConfigTest {

    @Test
    void passwordEncoder_encriptaYValidaConBCrypt() {
        PasswordEncoder encoder = new PasswordConfig().passwordEncoder();

        String hash = encoder.encode("secreto123");

        assertThat(hash).isNotEqualTo("secreto123").startsWith("$2");
        assertThat(encoder.matches("secreto123", hash)).isTrue();
        assertThat(encoder.matches("otra", hash)).isFalse();
    }
}
