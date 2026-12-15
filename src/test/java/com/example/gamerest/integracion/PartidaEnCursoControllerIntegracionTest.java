package com.example.gamerest.integracion;

import com.example.gamerest.controller.PartidaEnCursoController;
import com.example.gamerest.dto.PartidaEnCursoRequest;
import com.example.gamerest.dto.PartidaEnCursoResponse;
import com.example.gamerest.dto.PartidaResponse;
import com.example.gamerest.entity.Partida;
import com.example.gamerest.service.PartidaEnCursoService;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// J-18: RF-13 y RF-37 (partidas en curso en Redis) en la capa web
@WebMvcTest(PartidaEnCursoController.class)
class PartidaEnCursoControllerIntegracionTest extends ApiWebTest {

    @MockitoBean
    PartidaEnCursoService servicio;

    private static PartidaEnCursoResponse enCurso(Map<String, Object> marcador) {
        return new PartidaEnCursoResponse("pc1", "v1", null, null, "Duelo", null,
                LocalDateTime.of(2026, 12, 15, 10, 0), 42,
                List.of(new PartidaEnCursoRequest.Participante("j1", null, null),
                        new PartidaEnCursoRequest.Participante("j2", null, null)),
                marcador);
    }

    @Test
    void iniciarDevuelve201() throws Exception {
        sesionActiva();
        when(servicio.iniciar(any())).thenReturn(enCurso(Map.of()));

        mvc.perform(post("/api/partidas/en-curso").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"videojuegoId":"v1","modo":"Duelo",
                                 "participantes":[{"jugadorId":"j1"},{"jugadorId":"j2"}]}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("pc1"))
                .andExpect(jsonPath("$.tiempoTranscurridoSegundos").value(42));
    }

    @Test
    void iniciarConUnSoloParticipanteDevuelve400() throws Exception {
        sesionActiva();

        mvc.perform(post("/api/partidas/en-curso").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"videojuegoId":"","modo":"Duelo","participantes":[{"jugadorId":"j1"}]}"""))
                .andExpect(camposInvalidos("videojuegoId", "participantes"));
        verifyNoInteractions(servicio);
    }

    @Test
    void jugadorYaOcupadoDevuelve409() throws Exception {
        sesionActiva();
        when(servicio.iniciar(any())).thenThrow(new ResponseStatusException(CONFLICT,
                "El jugador j1 ya está en otra partida en curso"));

        mvc.perform(post("/api/partidas/en-curso").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"videojuegoId":"v1","modo":"Duelo",
                                 "participantes":[{"jugadorId":"j1"},{"jugadorId":"j2"}]}"""))
                .andExpect(problema(409));
    }

    // DEF-03: "participantes" no tiene @NotNull; @Size ignora null, así que una
    // petición sin participantes pasa la validación y el servicio falla con
    // NullPointerException (500 en el backend real). Quitar @Disabled al corregir.
    @Test
    void iniciarSinParticipantesDevuelve400() throws Exception {
        sesionActiva();

        mvc.perform(post("/api/partidas/en-curso").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"videojuegoId":"v1","modo":"Duelo"}"""))
                .andExpect(camposInvalidos("participantes"));
        verifyNoInteractions(servicio);
    }

    @Test
    void consultarYListar() throws Exception {
        when(servicio.consultar("pc1")).thenReturn(enCurso(Map.of()));
        when(servicio.listar("v1")).thenReturn(List.of(enCurso(Map.of())));

        mvc.perform(get("/api/partidas/en-curso/pc1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.participantes.length()").value(2));
        mvc.perform(get("/api/partidas/en-curso").param("videojuegoId", "v1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("pc1"));
    }

    @Test
    void partidaEnCursoInexistenteDevuelve404() throws Exception {
        when(servicio.consultar("nada")).thenThrow(
                new ResponseStatusException(NOT_FOUND, "No hay una partida en curso con ID: nada"));

        mvc.perform(get("/api/partidas/en-curso/nada")).andExpect(problema(404));
    }

    @Test
    void actualizarMarcador() throws Exception {
        sesionActiva();
        when(servicio.actualizarMarcador(eq("pc1"), any())).thenReturn(enCurso(Map.of("j1", 2)));

        mvc.perform(put("/api/partidas/en-curso/pc1/marcador").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"marcador":{"j1":2}}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.marcador.j1").value(2));
    }

    @Test
    void marcadorVacioDevuelve400() throws Exception {
        sesionActiva();

        mvc.perform(put("/api/partidas/en-curso/pc1/marcador").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"marcador":{}}"""))
                .andExpect(camposInvalidos("marcador"));
    }

    // RF-13: al finalizar se registra en MongoDB (201 con la partida persistida)
    @Test
    void finalizarDevuelve201ConLaPartidaRegistrada() throws Exception {
        sesionActiva();
        when(servicio.finalizar(eq("pc1"), any())).thenReturn(new PartidaResponse("p9", "v1", "t1",
                null, LocalDateTime.of(2026, 12, 15, 10, 0), 5, "Duelo", null, "VICTORIA",
                Partida.EstadoPartida.FINALIZADA, List.of()));

        mvc.perform(post("/api/partidas/en-curso/pc1/finalizar").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"resultado":"VICTORIA","participantes":[
                                  {"jugadorId":"j1","resultadoIndividual":"VICTORIA"},
                                  {"jugadorId":"j2","resultadoIndividual":"DERROTA"}]}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("FINALIZADA"));
    }

    @Test
    void finalizarSinResultadoNiParticipantesDevuelve400() throws Exception {
        sesionActiva();

        mvc.perform(post("/api/partidas/en-curso/pc1/finalizar").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"duracionMinutos":-3}"""))
                .andExpect(camposInvalidos("resultado", "participantes", "duracionMinutos"));
        verifyNoInteractions(servicio);
    }

    @Test
    void cancelarDevuelve204() throws Exception {
        sesionActiva();

        mvc.perform(delete("/api/partidas/en-curso/pc1").with(conToken()))
                .andExpect(status().isNoContent());
        verify(servicio).cancelar("pc1");
    }

    @Test
    void redisNoDisponibleDevuelve503() throws Exception {
        when(servicio.listar(null)).thenThrow(new ResponseStatusException(
                org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, "Redis no disponible"));

        mvc.perform(get("/api/partidas/en-curso")).andExpect(problema(503));
    }
}
