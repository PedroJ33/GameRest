package com.example.gamerest.integracion;

import com.example.gamerest.controller.PartidaController;
import com.example.gamerest.dto.PartidaRequest;
import com.example.gamerest.dto.PartidaResponse;
import com.example.gamerest.entity.Partida;
import com.example.gamerest.service.PartidaService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// J-18: RF-11, RF-12 y RF-14 en la capa web
@WebMvcTest(PartidaController.class)
class PartidaControllerIntegracionTest extends ApiWebTest {

    @MockitoBean
    PartidaService partidaService;

    private static final String VALIDA = """
            {"videojuegoId":"v1","fecha":"2026-12-15T10:00:00","duracionMinutos":30,
             "modo":"Duelo","resultado":"VICTORIA","estado":"FINALIZADA",
             "participantes":[
               {"jugadorId":"j1","resultadoIndividual":"VICTORIA","metricas":{"goles":3,"tiempo_posesion":"00:04:10"}},
               {"jugadorId":"j2","resultadoIndividual":"DERROTA","metricas":{"goles":1}}]}""";

    private static PartidaResponse respuesta() {
        return new PartidaResponse("p1", "v1", "t1", null, LocalDateTime.of(2026, 12, 15, 10, 0),
                30, "Duelo", null, "VICTORIA", Partida.EstadoPartida.FINALIZADA,
                List.of(new PartidaResponse.ParticipanteResponse("j1", null, null, "VICTORIA", Map.of("goles", 3))));
    }

    // Nota: registrar una partida responde 200 (no 201 como el resto de altas)
    @Test
    void registrarPartidaValidaConMetricasVariables() throws Exception {
        sesionActiva();
        when(partidaService.crearPartida(any())).thenReturn(respuesta());

        mvc.perform(post("/api/partidas").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON).content(VALIDA))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("p1"))
                .andExpect(jsonPath("$.temporadaId").value("t1"))
                .andExpect(jsonPath("$.participantes[0].metricas.goles").value(3));

        // Las métricas llegan al servicio con su tipo JSON (número o texto)
        ArgumentCaptor<PartidaRequest> captor = ArgumentCaptor.forClass(PartidaRequest.class);
        verify(partidaService).crearPartida(captor.capture());
        Map<String, Object> metricas = captor.getValue().participantes().get(0).metricas();
        assertEquals(3, ((Number) metricas.get("goles")).intValue());
        assertEquals("00:04:10", metricas.get("tiempo_posesion"));
    }

    @Test
    void partidaSinCamposObligatoriosDevuelve400ConErrores() throws Exception {
        sesionActiva();

        mvc.perform(post("/api/partidas").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(camposInvalidos("videojuegoId", "fecha", "duracionMinutos", "modo",
                        "estado", "participantes"));
        verifyNoInteractions(partidaService);
    }

    @Test
    void duracionNoPositivaYParticipanteSinJugadorDevuelven400() throws Exception {
        sesionActiva();

        mvc.perform(post("/api/partidas").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"videojuegoId":"v1","fecha":"2026-12-15T10:00:00","duracionMinutos":0,
                                 "modo":"Duelo","resultado":"VICTORIA","estado":"FINALIZADA",
                                 "participantes":[{"jugadorId":"","resultadoIndividual":"VICTORIA"}]}"""))
                .andExpect(camposInvalidos("duracionMinutos", "participantes[0].jugadorId"));
    }

    @Test
    void estadoDesconocidoDevuelve400() throws Exception {
        sesionActiva();

        mvc.perform(post("/api/partidas").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALIDA.replace("FINALIZADA", "PAUSADA")))
                .andExpect(problema(400));
        verifyNoInteractions(partidaService);
    }

    // RF-12: el servicio informa qué métrica es inválida
    @Test
    void metricaInvalidaSeInformaEn400() throws Exception {
        sesionActiva();
        when(partidaService.crearPartida(any()))
                .thenThrow(new IllegalArgumentException("Métrica no permitida para este videojuego: vuelo"));

        mvc.perform(post("/api/partidas").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON).content(VALIDA))
                .andExpect(problema(400))
                .andExpect(jsonPath("$.detail").value("Métrica no permitida para este videojuego: vuelo"));
    }

    // RF-14: historial paginado
    @Test
    void historialPaginadoDeJugadorEquipoYVideojuego() throws Exception {
        when(partidaService.historialJugador("j1", 1, 5))
                .thenReturn(new PageImpl<>(List.of(respuesta()), PageRequest.of(1, 5), 6));
        when(partidaService.historialEquipo("e1", 0, 10))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 10), 0));
        when(partidaService.historialVideojuego("v1", 0, 10))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 10), 0));
        when(partidaService.historialJugadorPorVideojuego("j1", "v1", 0, 10))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 10), 0));

        mvc.perform(get("/api/partidas/jugador/j1/historial").param("pagina", "1").param("tamano", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value("p1"));
        mvc.perform(get("/api/partidas/equipo/e1/historial")).andExpect(status().isOk());
        mvc.perform(get("/api/partidas/videojuego/v1/historial")).andExpect(status().isOk());
        mvc.perform(get("/api/partidas/jugador/j1/videojuego/v1/historial")).andExpect(status().isOk());
    }

    @Test
    void historialDeJugadorInexistenteDevuelve404() throws Exception {
        when(partidaService.historialJugador("nada", 0, 10))
                .thenThrow(new ResponseStatusException(NOT_FOUND, "No existe el jugador con ID: nada"));

        mvc.perform(get("/api/partidas/jugador/nada/historial")).andExpect(problema(404));
    }

    @Test
    void paginaNoNumericaDevuelve400() throws Exception {
        mvc.perform(get("/api/partidas/jugador/j1/historial").param("pagina", "uno"))
                .andExpect(problema(400));
    }
}
