package ms.usuarios.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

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

import ms.usuarios.dto.UsuarioRequestDTO;
import ms.usuarios.dto.UsuarioResponseDTO;
import ms.usuarios.exception.GlobalExceptionHandler;
import ms.usuarios.model.Rol;
import ms.usuarios.service.UsuarioService;

@ExtendWith(MockitoExtension.class)
class UsuarioControllerTest {

    @Mock
    private UsuarioService usuarioService;

    @InjectMocks
    private UsuarioController usuarioController;

    private MockMvc mockMvc;
    private UsuarioResponseDTO respuesta;

    private static final String JSON_VALIDO = """
        {"nombre":"Ana","email":"ana@duoc.cl","password":"secreto123","rol":"USUARIO"}
        """;

    @BeforeEach
    void setUp() {
        // MockMvc sin levantar Spring ni la base de datos: solo el controlador y el manejador de errores
        mockMvc = MockMvcBuilders.standaloneSetup(usuarioController)
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

        respuesta = new UsuarioResponseDTO();
        respuesta.setId(1L);
        respuesta.setNombre("Ana");
        respuesta.setEmail("ana@duoc.cl");
        respuesta.setRol(Rol.USUARIO);
        respuesta.setActivo(true);
    }

    @Test
    void registrar_datosValidos_retorna201() throws Exception {
        when(usuarioService.registrar(any(UsuarioRequestDTO.class))).thenReturn(respuesta);

        mockMvc.perform(post("/api/usuarios").contentType(MediaType.APPLICATION_JSON).content(JSON_VALIDO))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").value(1))
            .andExpect(jsonPath("$.email").value("ana@duoc.cl"));
    }

    @Test
    void registrar_datosInvalidos_retorna400ConErrores() throws Exception {
        String invalido = """
            {"nombre":"","email":"no-es-email","password":"123"}
            """;

        mockMvc.perform(post("/api/usuarios").contentType(MediaType.APPLICATION_JSON).content(invalido))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.mensaje").value("Error de validación"))
            .andExpect(jsonPath("$.errores.email").exists())
            .andExpect(jsonPath("$.errores.password").exists());

        verify(usuarioService, never()).registrar(any());
    }

    @Test
    void registrar_emailRepetido_retorna409() throws Exception {
        when(usuarioService.registrar(any(UsuarioRequestDTO.class)))
            .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "El email ya está registrado"));

        mockMvc.perform(post("/api/usuarios").contentType(MediaType.APPLICATION_JSON).content(JSON_VALIDO))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.mensaje").value("El email ya está registrado"));
    }

    @Test
    void buscarPorId_existente_retorna200() throws Exception {
        when(usuarioService.buscarPorId(1L)).thenReturn(respuesta);

        mockMvc.perform(get("/api/usuarios/1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.nombre").value("Ana"));
    }

    @Test
    void buscarPorId_inexistente_retorna404() throws Exception {
        when(usuarioService.buscarPorId(99L))
            .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado"));

        mockMvc.perform(get("/api/usuarios/99"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.status").value(404))
            .andExpect(jsonPath("$.mensaje").value("Usuario no encontrado"));
    }

    @Test
    void listar_retorna200ConLista() throws Exception {
        when(usuarioService.listar()).thenReturn(List.of(respuesta));

        mockMvc.perform(get("/api/usuarios"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].email").value("ana@duoc.cl"));
    }

    @Test
    void actualizar_datosValidos_retorna200() throws Exception {
        when(usuarioService.actualizar(eq(1L), any(UsuarioRequestDTO.class))).thenReturn(respuesta);

        mockMvc.perform(put("/api/usuarios/1").contentType(MediaType.APPLICATION_JSON).content(JSON_VALIDO))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(1));
    }

    @Test
    void eliminar_existente_retorna200ConMensaje() throws Exception {
        mockMvc.perform(delete("/api/usuarios/1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.mensaje").value("Usuario eliminado"));

        verify(usuarioService).eliminar(1L);
    }

    @Test
    void eliminar_inexistente_retorna404() throws Exception {
        doThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado"))
            .when(usuarioService).eliminar(99L);

        mockMvc.perform(delete("/api/usuarios/99"))
            .andExpect(status().isNotFound());
    }

    @Test
    void errorInesperado_retorna500SinDetalles() throws Exception {
        when(usuarioService.listar()).thenThrow(new IllegalStateException("fallo interno"));

        mockMvc.perform(get("/api/usuarios"))
            .andExpect(status().isInternalServerError())
            .andExpect(jsonPath("$.mensaje").value("Error interno del servidor"));
    }
}
