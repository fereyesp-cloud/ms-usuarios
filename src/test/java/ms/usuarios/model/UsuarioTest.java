package ms.usuarios.model;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class UsuarioTest {

    @Test
    void prePersist_asignaValoresPorDefecto() {
        Usuario usuario = new Usuario();

        usuario.prePersist();

        assertThat(usuario.getFechaRegistro()).isNotNull();
        assertThat(usuario.getActivo()).isTrue();
        assertThat(usuario.getRol()).isEqualTo(Rol.USUARIO);
    }

    @Test
    void prePersist_respetaValoresExistentes() {
        Usuario usuario = new Usuario();
        usuario.setActivo(false);
        usuario.setRol(Rol.ADMIN);

        usuario.prePersist();

        assertThat(usuario.getActivo()).isFalse();
        assertThat(usuario.getRol()).isEqualTo(Rol.ADMIN);
    }
}
