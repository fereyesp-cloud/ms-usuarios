package ms.usuarios.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import ms.usuarios.dto.LoginRequestDTO;
import ms.usuarios.dto.UsuarioRequestDTO;
import ms.usuarios.dto.UsuarioResponseDTO;
import ms.usuarios.model.Rol;
import ms.usuarios.model.Usuario;
import ms.usuarios.repository.UsuarioRepository;

@ExtendWith(MockitoExtension.class)
class UsuarioServiceTest {

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private UsuarioService usuarioService;

    private Usuario usuario;
    private UsuarioRequestDTO request;

    @BeforeEach
    void setUp() {
        usuario = new Usuario();
        usuario.setId(1L);
        usuario.setNombre("Ana");
        usuario.setEmail("ana@duoc.cl");
        usuario.setPassword("hash");
        usuario.setRol(Rol.USUARIO);
        usuario.setActivo(true);

        request = new UsuarioRequestDTO();
        request.setNombre("Ana");
        request.setEmail("ana@duoc.cl");
        request.setPassword("secreto123");
        request.setRol(Rol.USUARIO);
    }

    private void assertStatus(Runnable accion, HttpStatus esperado) {
        assertThatThrownBy(accion::run)
            .isInstanceOf(ResponseStatusException.class)
            .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode()).isEqualTo(esperado));
    }

    // ---------- registrar ----------

    @Test
    void registrar_guardaUsuarioConPasswordEncriptada() {
        when(usuarioRepository.existsByEmail("ana@duoc.cl")).thenReturn(false);
        when(passwordEncoder.encode("secreto123")).thenReturn("hash");
        when(usuarioRepository.save(any(Usuario.class))).thenReturn(usuario);

        UsuarioResponseDTO resultado = usuarioService.registrar(request);

        assertThat(resultado.getId()).isEqualTo(1L);
        assertThat(resultado.getEmail()).isEqualTo("ana@duoc.cl");
        verify(passwordEncoder).encode("secreto123");
    }

    @Test
    void registrar_emailRepetido_lanza409() {
        when(usuarioRepository.existsByEmail("ana@duoc.cl")).thenReturn(true);

        assertStatus(() -> usuarioService.registrar(request), HttpStatus.CONFLICT);
        verify(usuarioRepository, never()).save(any());
    }

    // ---------- buscarPorId ----------

    @Test
    void buscarPorId_existente_retornaUsuario() {
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(usuario));

        assertThat(usuarioService.buscarPorId(1L).getNombre()).isEqualTo("Ana");
    }

    @Test
    void buscarPorId_inexistente_lanza404() {
        when(usuarioRepository.findById(99L)).thenReturn(Optional.empty());

        assertStatus(() -> usuarioService.buscarPorId(99L), HttpStatus.NOT_FOUND);
    }

    // ---------- listar ----------

    @Test
    void listar_retornaTodosLosUsuarios() {
        when(usuarioRepository.findAll()).thenReturn(List.of(usuario));

        List<UsuarioResponseDTO> lista = usuarioService.listar();

        assertThat(lista).hasSize(1);
        assertThat(lista.get(0).getEmail()).isEqualTo("ana@duoc.cl");
    }

    // ---------- actualizar ----------

    @Test
    void actualizar_mismoEmail_actualizaDatosYRol() {
        request.setNombre("Ana María");
        request.setRol(Rol.MODERADOR);
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(usuario));
        when(passwordEncoder.encode("secreto123")).thenReturn("nuevoHash");
        when(usuarioRepository.save(usuario)).thenReturn(usuario);

        UsuarioResponseDTO resultado = usuarioService.actualizar(1L, request);

        assertThat(resultado.getNombre()).isEqualTo("Ana María");
        assertThat(resultado.getRol()).isEqualTo(Rol.MODERADOR);
        verify(usuarioRepository, never()).existsByEmail(any());
    }

    @Test
    void actualizar_sinRol_mantieneRolActual() {
        request.setRol(null);
        request.setEmail("nuevo@duoc.cl");
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(usuario));
        when(usuarioRepository.existsByEmail("nuevo@duoc.cl")).thenReturn(false);
        when(passwordEncoder.encode("secreto123")).thenReturn("nuevoHash");
        when(usuarioRepository.save(usuario)).thenReturn(usuario);

        UsuarioResponseDTO resultado = usuarioService.actualizar(1L, request);

        assertThat(resultado.getRol()).isEqualTo(Rol.USUARIO);
        assertThat(resultado.getEmail()).isEqualTo("nuevo@duoc.cl");
    }

    @Test
    void actualizar_emailDeOtroUsuario_lanza409() {
        request.setEmail("otro@duoc.cl");
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(usuario));
        when(usuarioRepository.existsByEmail("otro@duoc.cl")).thenReturn(true);

        assertStatus(() -> usuarioService.actualizar(1L, request), HttpStatus.CONFLICT);
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void actualizar_inexistente_lanza404() {
        when(usuarioRepository.findById(99L)).thenReturn(Optional.empty());

        assertStatus(() -> usuarioService.actualizar(99L, request), HttpStatus.NOT_FOUND);
    }

    // ---------- eliminar ----------

    @Test
    void eliminar_existente_borraUsuario() {
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(usuario));

        usuarioService.eliminar(1L);

        verify(usuarioRepository).delete(usuario);
    }

    @Test
    void eliminar_inexistente_lanza404() {
        when(usuarioRepository.findById(99L)).thenReturn(Optional.empty());

        assertStatus(() -> usuarioService.eliminar(99L), HttpStatus.NOT_FOUND);
        verify(usuarioRepository, never()).delete(any());
    }

    // ---------- login ----------

    private LoginRequestDTO login(String email, String password) {
        LoginRequestDTO dto = new LoginRequestDTO();
        dto.setEmail(email);
        dto.setPassword(password);
        return dto;
    }

    @Test
    void login_credencialesCorrectas_retornaUsuario() {
        when(usuarioRepository.findByEmail("ana@duoc.cl")).thenReturn(Optional.of(usuario));
        when(passwordEncoder.matches("secreto123", "hash")).thenReturn(true);

        UsuarioResponseDTO resultado = usuarioService.login(login("ana@duoc.cl", "secreto123"));

        assertThat(resultado.getId()).isEqualTo(1L);
    }

    @Test
    void login_emailNoRegistrado_lanza401() {
        when(usuarioRepository.findByEmail("nadie@duoc.cl")).thenReturn(Optional.empty());

        assertStatus(() -> usuarioService.login(login("nadie@duoc.cl", "x")), HttpStatus.UNAUTHORIZED);
    }

    @Test
    void login_passwordIncorrecta_lanza401() {
        when(usuarioRepository.findByEmail("ana@duoc.cl")).thenReturn(Optional.of(usuario));
        when(passwordEncoder.matches("mala", "hash")).thenReturn(false);

        assertStatus(() -> usuarioService.login(login("ana@duoc.cl", "mala")), HttpStatus.UNAUTHORIZED);
    }

    @Test
    void login_usuarioDesactivado_lanza403() {
        usuario.setActivo(false);
        when(usuarioRepository.findByEmail("ana@duoc.cl")).thenReturn(Optional.of(usuario));
        when(passwordEncoder.matches("secreto123", "hash")).thenReturn(true);

        assertStatus(() -> usuarioService.login(login("ana@duoc.cl", "secreto123")), HttpStatus.FORBIDDEN);
    }
}
