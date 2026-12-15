package com.example.gamerest.integracion;

import com.example.gamerest.controller.EquipoController;
import com.example.gamerest.dto.EquipoResponse;
import com.example.gamerest.entity.Equipo;
import com.example.gamerest.service.EquipoService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// J-18: RF-16 a RF-19 en la capa web. El jugador que actúa sale siempre del
// token (atributo que pone JwtAuthenticationFilter), no del cuerpo.
@WebMvcTest(EquipoController.class)
class EquipoControllerIntegracionTest extends ApiWebTest {

    @MockitoBean
    EquipoService equipoService;

    private static EquipoResponse equipo() {
        return new EquipoResponse("e1", "QA-Equipo", "QAE", "Colombia", JUGADOR_ID,
                LocalDateTime.of(2026, 12, 15, 9, 0),
                List.of(new Equipo.Miembro(JUGADOR_ID, "CAPITAN", LocalDateTime.of(2026, 12, 15, 9, 0), null)),
                new Equipo.Estadisticas(0, 0, 0, 0));
    }

    @Test
    void crearEquipoUsaElJugadorDelToken() throws Exception {
        sesionActiva();
        when(equipoService.crearEquipo(any(), eq(JUGADOR_ID))).thenReturn(equipo());

        mvc.perform(post("/api/equipos").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nombre":"QA-Equipo","tag":"QAE","pais":"Colombia","capitanId":"%s"}"""
                                .formatted(JUGADOR_ID)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.capitanId").value(JUGADOR_ID))
                .andExpect(jsonPath("$.miembros[0].rol").value("CAPITAN"));
        verify(equipoService).crearEquipo(any(), eq(JUGADOR_ID));
    }

    @Test
    void crearEquipoSinCamposDevuelve400() throws Exception {
        sesionActiva();

        mvc.perform(post("/api/equipos").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(camposInvalidos("nombre", "tag", "pais", "capitanId"));
        verifyNoInteractions(equipoService);
    }

    @Test
    void reglasDelServicioSeTraducenA403Y409() throws Exception {
        sesionActiva();
        when(equipoService.crearEquipo(any(), eq(JUGADOR_ID))).thenThrow(new ResponseStatusException(
                FORBIDDEN, "El capitán del equipo debe ser el jugador autenticado"),
                new ResponseStatusException(CONFLICT, "Ya existe un equipo con ese nombre"));
        String cuerpo = """
                {"nombre":"QA-Equipo","tag":"QAE","pais":"Colombia","capitanId":"otro"}""";

        mvc.perform(post("/api/equipos").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(problema(403));
        mvc.perform(post("/api/equipos").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(problema(409));
    }

    // RF-17 / RF-18
    @Test
    void administrarMiembrosYCapitania() throws Exception {
        sesionActiva();
        when(equipoService.agregarMiembro(eq("e1"), any(), eq(JUGADOR_ID))).thenReturn(equipo());
        when(equipoService.retirarMiembro("e1", "j2", JUGADOR_ID)).thenReturn(equipo());
        when(equipoService.cambiarCapitan(eq("e1"), any(), eq(JUGADOR_ID))).thenReturn(equipo());

        mvc.perform(post("/api/equipos/e1/miembros").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"jugadorId":"j2","rol":"Soporte"}"""))
                .andExpect(status().isOk());
        mvc.perform(post("/api/equipos/e1/miembros").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(camposInvalidos("jugadorId", "rol"));
        mvc.perform(delete("/api/equipos/e1/miembros/j2").with(conToken()))
                .andExpect(status().isOk());
        mvc.perform(put("/api/equipos/e1/capitan").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"nuevoCapitanId":"j2"}"""))
                .andExpect(status().isOk());
    }

    // RF-19
    @Test
    void consultarEquipoMiembrosYEstadisticas() throws Exception {
        when(equipoService.buscarPorId("e1")).thenReturn(equipo());
        when(equipoService.consultarEstadisticas("e1")).thenReturn(new Equipo.Estadisticas(5, 3, 2, 1));

        mvc.perform(get("/api/equipos/e1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.tag").value("QAE"));
        mvc.perform(get("/api/equipos/e1/miembros")).andExpect(status().isOk());
        mvc.perform(get("/api/equipos/e1/miembros/historial")).andExpect(status().isOk());
        mvc.perform(get("/api/equipos/e1/estadisticas")).andExpect(status().isOk())
                .andExpect(jsonPath("$.victorias").value(3))
                .andExpect(jsonPath("$.torneosGanados").value(1));
    }
}
