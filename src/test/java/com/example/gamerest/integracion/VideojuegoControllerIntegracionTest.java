package com.example.gamerest.integracion;

import com.example.gamerest.controller.VideojuegoController;
import com.example.gamerest.dto.VideojuegoResponse;
import com.example.gamerest.entity.Videojuego;
import com.example.gamerest.service.SteamService;
import com.example.gamerest.service.VideojuegoService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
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

// J-18: RF-01 a RF-04 en la capa web
@WebMvcTest(VideojuegoController.class)
class VideojuegoControllerIntegracionTest extends ApiWebTest {

    @MockitoBean
    VideojuegoService videojuegoService;

    @MockitoBean
    SteamService steamService;

    private static final String VALIDO = """
            {"titulo":"QA-Juego","genero":"MOBA","plataformas":["PC"],"desarrolladora":"QA",
             "fechaLanzamiento":"2026-01-01","modos":["Normal"],
             "atributosEspecificos":{"campeones":["A","B"],"roles":["Top"]},
             "metricasPartida":[{"nombre":"oro","tipo":"NUMERO","obligatoria":true},
                                {"nombre":"rol","tipo":"TEXTO","obligatoria":false}]}""";

    private static VideojuegoResponse respuesta() {
        return new VideojuegoResponse("v1", "QA-Juego", "MOBA", List.of("PC"), "QA",
                LocalDate.of(2026, 1, 1), List.of("Normal"),
                Map.of("campeones", List.of("A", "B")),
                List.of(new Videojuego.MetricaPartida("oro", Videojuego.TipoMetrica.NUMERO, true)),
                null, true);
    }

    @Test
    void registrarDevuelve201ConAtributosYMetricas() throws Exception {
        sesionActiva();
        when(videojuegoService.registrar(any())).thenReturn(respuesta());

        mvc.perform(post("/api/videojuegos").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON).content(VALIDO))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("v1"))
                .andExpect(jsonPath("$.atributosEspecificos.campeones[1]").value("B"))
                .andExpect(jsonPath("$.metricasPartida[0].tipo").value("NUMERO"))
                .andExpect(jsonPath("$.activo").value(true));
    }

    @Test
    void registrarSinCamposObligatoriosDevuelve400ConErrores() throws Exception {
        sesionActiva();

        mvc.perform(post("/api/videojuegos").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"plataformas":[],"modos":[]}"""))
                .andExpect(camposInvalidos("titulo", "genero", "plataformas", "modos"));
        verifyNoInteractions(videojuegoService);
    }

    // RF-03: @Valid recorre la lista de métricas
    @Test
    void metricaSinNombreDevuelve400ConElCampoAnidado() throws Exception {
        sesionActiva();

        mvc.perform(post("/api/videojuegos").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"titulo":"QA","genero":"MOBA","plataformas":["PC"],"modos":["N"],
                                 "metricasPartida":[{"nombre":"","tipo":"NUMERO","obligatoria":true}]}"""))
                .andExpect(camposInvalidos("metricasPartida[0].nombre"));
    }

    @Test
    void tipoDeMetricaDesconocidoDevuelve400() throws Exception {
        sesionActiva();

        mvc.perform(post("/api/videojuegos").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"titulo":"QA","genero":"MOBA","plataformas":["PC"],"modos":["N"],
                                 "metricasPartida":[{"nombre":"oro","tipo":"COLOR","obligatoria":true}]}"""))
                .andExpect(problema(400));
        verifyNoInteractions(videojuegoService);
    }

    // RF-01: reglas que valida el servicio (género, métricas) llegan como 400
    @Test
    void reglaDeNegocioDelServicioDevuelve400() throws Exception {
        sesionActiva();
        when(videojuegoService.registrar(any())).thenThrow(new IllegalArgumentException(
                "Género no permitido. Géneros disponibles: [MOBA]"));

        mvc.perform(post("/api/videojuegos").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON).content(VALIDO))
                .andExpect(problema(400))
                .andExpect(jsonPath("$.detail").value("Género no permitido. Géneros disponibles: [MOBA]"));
    }

    @Test
    void tituloRepetidoDevuelve409() throws Exception {
        sesionActiva();
        when(videojuegoService.registrar(any())).thenThrow(
                new ResponseStatusException(CONFLICT, "Ya existe un videojuego con ese título"));

        mvc.perform(post("/api/videojuegos").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON).content(VALIDO))
                .andExpect(problema(409));
    }

    // RF-04
    @Test
    void consultarActualizarYDesactivar() throws Exception {
        sesionActiva();
        when(videojuegoService.buscarPorId("v1")).thenReturn(respuesta());
        when(videojuegoService.actualizar(eq("v1"), any())).thenReturn(respuesta());

        mvc.perform(get("/api/videojuegos/v1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.titulo").value("QA-Juego"));
        mvc.perform(put("/api/videojuegos/v1").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON).content(VALIDO))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/videojuegos/v1").with(conToken()))
                .andExpect(status().isNoContent());

        verify(videojuegoService).desactivar("v1");
    }

    @Test
    void filtrosDelCatalogo() throws Exception {
        when(videojuegoService.filtrarPorGenero("MOBA")).thenReturn(List.of(respuesta()));

        mvc.perform(get("/api/videojuegos/genero/MOBA"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].genero").value("MOBA"));
        mvc.perform(get("/api/videojuegos/plataforma/PC")).andExpect(status().isOk());
        mvc.perform(get("/api/videojuegos/desarrolladora/QA")).andExpect(status().isOk());
    }

    @Test
    void videojuegoInexistenteDevuelve404() throws Exception {
        when(videojuegoService.buscarPorId("nada"))
                .thenThrow(new ResponseStatusException(NOT_FOUND, "No existe el videojuego con ID: nada"));

        mvc.perform(get("/api/videojuegos/nada")).andExpect(problema(404));
    }

    // RF-05: el id de Steam es numérico
    @Test
    void steamAppIdNoNumericoDevuelve400() throws Exception {
        mvc.perform(get("/api/videojuegos/steam/abc")).andExpect(problema(400));
        verifyNoInteractions(steamService);
    }

    @Test
    void errorInesperadoDevuelve500SinDetallesInternos() throws Exception {
        when(videojuegoService.listar()).thenThrow(new IllegalStateException("detalle interno secreto"));

        mvc.perform(get("/api/videojuegos"))
                .andExpect(problema(500))
                .andExpect(jsonPath("$.detail").value("Error interno del servidor"));
    }
}
