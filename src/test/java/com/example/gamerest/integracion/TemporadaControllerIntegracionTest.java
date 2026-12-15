package com.example.gamerest.integracion;

import com.example.gamerest.controller.EstadisticaTemporadaController;
import com.example.gamerest.controller.TemporadaController;
import com.example.gamerest.dto.EstadisticaTemporadaResponse;
import com.example.gamerest.dto.TemporadaResponse;
import com.example.gamerest.entity.Temporada;
import com.example.gamerest.service.EstadisticaTemporadaService;
import com.example.gamerest.service.TemporadaService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// J-18: RF-25, RF-26 y RF-27 en la capa web
@WebMvcTest({TemporadaController.class, EstadisticaTemporadaController.class})
class TemporadaControllerIntegracionTest extends ApiWebTest {

    @MockitoBean
    TemporadaService temporadaService;

    @MockitoBean
    EstadisticaTemporadaService estadisticaService;

    private static TemporadaResponse temporada(Temporada.EstadoTemporada estado) {
        return new TemporadaResponse("t1", "QA-Temporada", LocalDate.of(2027, 7, 1),
                LocalDate.of(2027, 12, 31), estado);
    }

    private static final String VALIDA = """
            {"nombre":"QA-Temporada","fechaInicio":"2027-07-01","fechaFin":"2027-12-31"}""";

    @Test
    void crearDevuelve201() throws Exception {
        sesionActiva();
        when(temporadaService.crearTemporada(any())).thenReturn(temporada(Temporada.EstadoTemporada.ACTIVA));

        mvc.perform(post("/api/temporadas").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON).content(VALIDA))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("ACTIVA"))
                .andExpect(jsonPath("$.fechaInicio").value("2027-07-01"));
    }

    @Test
    void crearSinCamposDevuelve400ConErrores() throws Exception {
        sesionActiva();

        mvc.perform(post("/api/temporadas").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(camposInvalidos("nombre", "fechaInicio", "fechaFin"));
        verifyNoInteractions(temporadaService);
    }

    @Test
    void fechaMalFormadaDevuelve400() throws Exception {
        sesionActiva();

        mvc.perform(post("/api/temporadas").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALIDA.replace("2027-07-01", "01/07/2027")))
                .andExpect(problema(400));
        verifyNoInteractions(temporadaService);
    }

    // RF-25: fechas superpuestas (regla del servicio) -> 400
    @Test
    void fechasSuperpuestasDevuelven400() throws Exception {
        sesionActiva();
        when(temporadaService.crearTemporada(any())).thenThrow(new IllegalArgumentException(
                "Las fechas se superponen con otra temporada registrada"));

        mvc.perform(post("/api/temporadas").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON).content(VALIDA))
                .andExpect(problema(400))
                .andExpect(jsonPath("$.detail").value("Las fechas se superponen con otra temporada registrada"));
    }

    // RF-25: solo una activa -> 409
    @Test
    void otraTemporadaActivaDevuelve409() throws Exception {
        sesionActiva();
        when(temporadaService.crearTemporada(any())).thenThrow(
                new ResponseStatusException(CONFLICT, "Ya existe una temporada activa"));

        mvc.perform(post("/api/temporadas").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON).content(VALIDA))
                .andExpect(problema(409));
    }

    @Test
    void consultarListarYFiltrarPorEstado() throws Exception {
        when(temporadaService.buscarPorId("t1")).thenReturn(temporada(Temporada.EstadoTemporada.ACTIVA));
        when(temporadaService.listarPorEstado(Temporada.EstadoTemporada.ACTIVA))
                .thenReturn(List.of(temporada(Temporada.EstadoTemporada.ACTIVA)));
        when(temporadaService.buscarPorId("nada"))
                .thenThrow(new ResponseStatusException(NOT_FOUND, "No se encontró la temporada con ID: nada"));

        mvc.perform(get("/api/temporadas")).andExpect(status().isOk());
        mvc.perform(get("/api/temporadas/t1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("QA-Temporada"));
        mvc.perform(get("/api/temporadas/estado/ACTIVA")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("t1"));
        mvc.perform(get("/api/temporadas/estado/ABIERTA")).andExpect(problema(400));
        mvc.perform(get("/api/temporadas/nada")).andExpect(problema(404));
    }

    // RF-26 (solo la capa web: el cierre real no se probó contra Atlas)
    @Test
    void cerrarTemporada() throws Exception {
        sesionActiva();
        when(temporadaService.cerrarTemporada("t1")).thenReturn(temporada(Temporada.EstadoTemporada.FINALIZADA));
        when(temporadaService.cerrarTemporada("t2"))
                .thenThrow(new IllegalArgumentException("La temporada no se encuentra activa"));

        mvc.perform(put("/api/temporadas/t1/cerrar").with(conToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("FINALIZADA"));
        mvc.perform(put("/api/temporadas/t2/cerrar").with(conToken()))
                .andExpect(problema(400));
    }

    // RF-27
    @Test
    void estadisticasPorTemporadaYRelleno() throws Exception {
        sesionActiva();
        when(estadisticaService.listarPorJugador("j1")).thenReturn(List.of(new EstadisticaTemporadaResponse(
                "e1", "t1", "j1", "v1", 3, 2, 1, 66.7, 20.0, Map.of("goles", 2.5))));
        when(estadisticaService.rellenarFaltantes()).thenReturn(4);

        mvc.perform(get("/api/estadisticas-temporada/jugador/j1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].partidasJugadas").value(3))
                .andExpect(jsonPath("$[0].metricasPromedio.goles").value(2.5));
        mvc.perform(get("/api/estadisticas-temporada/temporada/t1")).andExpect(status().isOk());
        mvc.perform(post("/api/estadisticas-temporada/rellenar").with(conToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.registrosCreados").value(4));
    }
}
