package ms.usuarios.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import ms.usuarios.dto.LoginRequestDTO;
import ms.usuarios.dto.UsuarioResponseDTO;
import ms.usuarios.exception.GlobalExceptionHandler;
import ms.usuarios.model.Rol;
import ms.usuarios.service.UsuarioService;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    @Mock
    private UsuarioService usuarioService;

    @InjectMocks
    private AuthController authController;

    private MockMvc mockMvc;

    private static final String LOGIN_JSON = """
        {"email":"ana@duoc.cl","password":"secreto123"}
        """;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(authController)
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
    }

    @Test
    void login_correcto_retorna200ConUsuario() throws Exception {
        UsuarioResponseDTO respuesta = new UsuarioResponseDTO();
        respuesta.setId(1L);
        respuesta.setEmail("ana@duoc.cl");
        respuesta.setRol(Rol.ADMIN);
        when(usuarioService.login(any(LoginRequestDTO.class))).thenReturn(respuesta);

        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(LOGIN_JSON))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(1))
            .andExpect(jsonPath("$.rol").value("ADMIN"));
    }

    @Test
    void login_credencialesIncorrectas_retorna401() throws Exception {
        when(usuarioService.login(any(LoginRequestDTO.class)))
            .thenThrow(new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Email o contraseña incorrectos"));

        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(LOGIN_JSON))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.mensaje").value("Email o contraseña incorrectos"));
    }

    @Test
    void login_sinDatos_retorna400() throws Exception {
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores.email").exists())
            .andExpect(jsonPath("$.errores.password").exists());
    }
}
