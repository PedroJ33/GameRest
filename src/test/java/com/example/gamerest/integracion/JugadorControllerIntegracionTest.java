package com.example.gamerest.integracion;

import com.example.gamerest.controller.JugadorController;
import com.example.gamerest.controller.SesionController;
import com.example.gamerest.dto.JugadorResponse;
import com.example.gamerest.dto.LoginResponse;
import com.example.gamerest.service.JugadorService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// J-18: RF-06, RF-07, RF-08, RF-10 y RF-38 en la capa web
@WebMvcTest({JugadorController.class, SesionController.class})
class JugadorControllerIntegracionTest extends ApiWebTest {

    @MockitoBean
    JugadorService jugadorService;

    private static JugadorResponse jugador() {
        JugadorResponse j = new JugadorResponse();
        j.setId(JUGADOR_ID);
        j.setAlias("QA-Jugador");
        j.setCorreo("qa@qa.test");
        return j;
    }

    // RF-06
    @Test
    void registroValidoDevuelve201SinContrasena() throws Exception {
        when(jugadorService.registrarJugador(any())).thenReturn(jugador());

        mvc.perform(post("/api/jugadores/registro").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"alias":"QA-Jugador","correo":"qa@qa.test","password":"Clave123!",
                                 "pais":"Colombia","plataformas":["PC"],"generosFavoritos":["MOBA"]}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(JUGADOR_ID))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void registroSinCamposObligatoriosDevuelve400ConErrores() throws Exception {
        mvc.perform(post("/api/jugadores/registro").contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(camposInvalidos("alias", "correo", "password"));
        verifyNoInteractions(jugadorService);
    }

    @Test
    void registroConCorreoMalFormadoDevuelve400() throws Exception {
        mvc.perform(post("/api/jugadores/registro").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"alias":"QA","correo":"no-es-correo","password":"x"}"""))
                .andExpect(camposInvalidos("correo"))
                .andExpect(jsonPath("$.errores.correo").value("El correo no tiene un formato válido"));
    }

    @Test
    void registroDuplicadoDevuelve409() throws Exception {
        when(jugadorService.registrarJugador(any()))
                .thenThrow(new ResponseStatusException(CONFLICT, "El correo ya está registrado"));

        mvc.perform(post("/api/jugadores/registro").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"alias":"QA","correo":"qa@qa.test","password":"x"}"""))
                .andExpect(problema(409))
                .andExpect(jsonPath("$.detail").value("El correo ya está registrado"));
    }

    @Test
    void cuerpoJsonMalFormadoDevuelve400() throws Exception {
        mvc.perform(post("/api/jugadores/registro").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"alias\":"))
                .andExpect(problema(400));
    }

    // RF-07 / RF-38
    @Test
    void loginCorrectoAbreLaSesion() throws Exception {
        when(jugadorService.iniciarSesion(any()))
                .thenReturn(new LoginResponse("Inicio de sesión exitoso", "tk", "Bearer", jugador()));

        mvc.perform(post("/api/jugadores/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"correo":"qa@qa.test","password":"Clave123!"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("tk"))
                .andExpect(jsonPath("$.tipo").value("Bearer"));
        verify(sesionService).abrir("tk");
    }

    @Test
    void loginConCredencialesMalasDevuelve401YNoAbreSesion() throws Exception {
        when(jugadorService.iniciarSesion(any()))
                .thenThrow(new ResponseStatusException(UNAUTHORIZED, "Credenciales incorrectas"));

        mvc.perform(post("/api/jugadores/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"correo":"qa@qa.test","password":"mala"}"""))
                .andExpect(problema(401))
                .andExpect(jsonPath("$.detail").value("Credenciales incorrectas"));
        verify(sesionService, never()).abrir(anyString());
    }

    @Test
    void loginSinCamposDevuelve400() throws Exception {
        mvc.perform(post("/api/jugadores/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(camposInvalidos("correo", "password"));
    }

    // RF-08: solo el propio perfil
    @Test
    void actualizarPerfilDeOtroJugadorDevuelve403() throws Exception {
        sesionActiva();

        mvc.perform(put("/api/jugadores/otro-jugador").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"alias":"QA","correo":"qa@qa.test"}"""))
                .andExpect(problema(403));
        verify(jugadorService, never()).actualizarPerfil(anyString(), any());
    }

    @Test
    void actualizarPropioPerfilDevuelve200() throws Exception {
        sesionActiva();
        when(jugadorService.actualizarPerfil(eq(JUGADOR_ID), any())).thenReturn(jugador());

        mvc.perform(put("/api/jugadores/" + JUGADOR_ID).with(conToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"alias":"QA-Jugador","correo":"qa@qa.test","pais":"Perú"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alias").value("QA-Jugador"));
    }

    @Test
    void actualizarPerfilConDatosInvalidosDevuelve400() throws Exception {
        sesionActiva();

        mvc.perform(put("/api/jugadores/" + JUGADOR_ID).with(conToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"alias":"","correo":"malo"}"""))
                .andExpect(camposInvalidos("alias", "correo"));
    }

    @Test
    void jugadorInexistenteDevuelve404() throws Exception {
        when(jugadorService.buscarPorId("nada"))
                .thenThrow(new ResponseStatusException(NOT_FOUND, "Jugador no encontrado"));

        mvc.perform(get("/api/jugadores/nada")).andExpect(problema(404));
    }

    // RF-10
    @Test
    void buscarYFiltrarJugadores() throws Exception {
        when(jugadorService.buscarPorAlias("QA")).thenReturn(List.of(jugador()));

        mvc.perform(get("/api/jugadores/buscar").param("alias", "QA"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].alias").value("QA-Jugador"));
        mvc.perform(get("/api/jugadores/pais/Colombia")).andExpect(status().isOk());
        mvc.perform(get("/api/jugadores/plataforma/PC")).andExpect(status().isOk());
        mvc.perform(get("/api/jugadores/genero/MOBA")).andExpect(status().isOk());
        mvc.perform(get("/api/jugadores/nivel/2")).andExpect(status().isOk());
    }

    @Test
    void nivelNoNumericoDevuelve400() throws Exception {
        mvc.perform(get("/api/jugadores/nivel/abc")).andExpect(problema(400));
    }

    @Test
    void buscarSinAliasDevuelve400() throws Exception {
        mvc.perform(get("/api/jugadores/buscar")).andExpect(problema(400));
    }

    // RF-38: la sesión vencida entre el filtro y la consulta responde 401
    @Test
    void sesionVencidaAlConsultarDevuelve401() throws Exception {
        sesionActiva();
        when(sesionService.consultar(TOKEN))
                .thenThrow(new ResponseStatusException(UNAUTHORIZED, "La sesión expiró"));

        mvc.perform(get("/api/jugadores/sesion").with(conToken())).andExpect(problema(401));
    }
}
