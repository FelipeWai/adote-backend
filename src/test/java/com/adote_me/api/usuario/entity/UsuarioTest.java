package com.adote_me.api.usuario.entity;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static com.adote_me.api.usuario.enums.StatusUsuario.ATIVO;
import static com.adote_me.api.usuario.enums.StatusUsuario.INATIVO;
import static com.adote_me.api.usuario.enums.StatusUsuario.PENDENTE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

class UsuarioTest {

    private final Usuario usuario = new Usuario(null, "Pessoa", "12345678901", "pessoa@example.org", "hash");

    @Test
    void shouldActivatePendingUser() {
        assertThat(usuario.getStatus()).isEqualTo(PENDENTE);

        usuario.ativar();

        assertThat(usuario.getStatus()).isEqualTo(ATIVO);
    }

    @Test
    void shouldRejectActivationOfActiveUserAndKeepStatus() {
        usuario.ativar();

        assertThatIllegalStateException().isThrownBy(usuario::ativar);

        assertThat(usuario.getStatus()).isEqualTo(ATIVO);
    }

    @Test
    void shouldRejectActivationOfInactiveUserAndKeepStatus() {
        ReflectionTestUtils.setField(usuario, "status", INATIVO);

        assertThatIllegalStateException().isThrownBy(usuario::ativar);

        assertThat(usuario.getStatus()).isEqualTo(INATIVO);
    }
}
