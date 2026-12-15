package com.example.gamerest.integracion;

import com.example.gamerest.controller.TorneoController;
import com.example.gamerest.dto.PosicionResponse;
import com.example.gamerest.dto.TorneoResponse;
import com.example.gamerest.entity.Torneo;
import com.example.gamerest.service.TorneoService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// J-18: RF-20 a RF-24 y RF-48 en la capa web
@WebMvcTest(TorneoController.class)
class TorneoControllerIntegracionTest extends ApiWebTest {

    @MockitoBean
    TorneoService torneoService;

    private static final String VALIDO = """
            {"nombre":"QA-Liga","videojuegoId":"v1","temporadaId":"t1",
             "fechaInicio":"2026-12-15","fechaFin":"2026-12-31",
             "formato":"LIGA","tipo":"INDIVIDUAL"}""";

    private static TorneoResponse torneo(Torneo.Estado estado, String ganador) {
        return new TorneoResponse("to1", "QA-Liga", "v1", "t1", estado,
                LocalDate.of(2026, 12, 15), LocalDate.of(2026, 12, 31),
                Torneo.Formato.LIGA, Torneo.Tipo.INDIVIDUAL, new ArrayList<>(List.of("j1", "j2")),
                ganador, new ArrayList<>());
    }

    // RF-20
    @Test
    void crearDevuelve201EnInscripciones() throws Exception {
        sesionActiva();
        when(torneoService.crear(any())).thenReturn(torneo(Torneo.Estado.INSCRIPCIONES, null));

        mvc.perform(post("/api/torneos").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON).content(VALIDO))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("INSCRIPCIONES"))
                .andExpect(jsonPath("$.fechaInicio").value("2026-12-15"));
    }

    @Test
    void crearSinCamposDevuelve400ConErrores() throws Exception {
        sesionActiva();

        mvc.perform(post("/api/torneos").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(camposInvalidos("nombre", "videojuegoId", "temporadaId",
                        "fechaInicio", "fechaFin", "formato", "tipo"));
        verifyNoInteractions(torneoService);
    }

    @Test
    void formatoDesconocidoDevuelve400() throws Exception {
        sesionActiva();

        mvc.perform(post("/api/torneos").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALIDO.replace("LIGA", "SUIZO")))
                .andExpect(problema(400));
        verifyNoInteractions(torneoService);
    }

    @Test
    void fechasFueraDeLaTemporadaDevuelven400() throws Exception {
        sesionActiva();
        when(torneoService.crear(any())).thenThrow(new ResponseStatusException(BAD_REQUEST,
                "Las fechas del torneo deben estar dentro de la temporada"));

        mvc.perform(post("/api/torneos").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON).content(VALIDO))
                .andExpect(problema(400));
    }

    @Test
    void listarConFiltroDeEstado() throws Exception {
        when(torneoService.listar(Torneo.Estado.EN_CURSO, null))
                .thenReturn(List.of(torneo(Torneo.Estado.EN_CURSO, null)));

        mvc.perform(get("/api/torneos").param("estado", "EN_CURSO"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].estado").value("EN_CURSO"));
        mvc.perform(get("/api/torneos").param("estado", "XYZ")).andExpect(problema(400));
    }

    // RF-21
    @Test
    void inscribirDevuelve201YSinParticipante400() throws Exception {
        sesionActiva();
        when(torneoService.inscribir("to1", "j3")).thenReturn(torneo(Torneo.Estado.INSCRIPCIONES, null));

        mvc.perform(post("/api/torneos/to1/inscritos").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"participanteId":"j3"}"""))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/torneos/to1/inscritos").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(camposInvalidos("participanteId"));
    }

    @Test
    void inscripcionDuplicadaOTardiaDevuelve409() throws Exception {
        sesionActiva();
        when(torneoService.inscribir("to1", "j1")).thenThrow(
                new ResponseStatusException(CONFLICT, "El participante ya está inscrito"));

        mvc.perform(post("/api/torneos/to1/inscritos").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"participanteId":"j1"}"""))
                .andExpect(problema(409));
    }

    @Test
    void retirarInscripcion() throws Exception {
        sesionActiva();
        when(torneoService.retirarInscripcion("to1", "j1")).thenReturn(torneo(Torneo.Estado.INSCRIPCIONES, null));

        mvc.perform(delete("/api/torneos/to1/inscritos/j1").with(conToken()))
                .andExpect(status().isOk());
    }

    // RF-22
    @Test
    void programarFaseValidaYConEnfrentamientoIncompleto() throws Exception {
        sesionActiva();
        when(torneoService.agregarFase(eq("to1"), any())).thenReturn(torneo(Torneo.Estado.EN_CURSO, null));

        mvc.perform(post("/api/torneos/to1/fases").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"nombre":"Jornada 1","enfrentamientos":[
                                  {"participanteAId":"j1","participanteBId":"j2"}]}"""))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/torneos/to1/fases").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"nombre":"Jornada 2","enfrentamientos":[{"participanteAId":"j1"}]}"""))
                .andExpect(camposInvalidos("enfrentamientos[0].participanteBId"));

        mvc.perform(post("/api/torneos/to1/fases").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"nombre":"","enfrentamientos":[]}"""))
                .andExpect(camposInvalidos("nombre", "enfrentamientos"));
    }

    @Test
    void registrarGanadorYAsociarPartida() throws Exception {
        sesionActiva();
        when(torneoService.registrarGanadorEnfrentamiento("to1", 1, 1, "j1"))
                .thenReturn(torneo(Torneo.Estado.EN_CURSO, null));
        when(torneoService.asociarPartida("to1", 1, 1, "p1"))
                .thenReturn(torneo(Torneo.Estado.EN_CURSO, null));

        mvc.perform(post("/api/torneos/to1/fases/1/enfrentamientos/1/ganador").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"ganadorId":"j1"}"""))
                .andExpect(status().isOk());
        mvc.perform(post("/api/torneos/to1/fases/1/enfrentamientos/1/partida").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"partidaId":"p1"}"""))
                .andExpect(status().isOk());
        mvc.perform(post("/api/torneos/to1/fases/1/enfrentamientos/1/partida").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(camposInvalidos("partidaId"));
        mvc.perform(post("/api/torneos/to1/fases/uno/enfrentamientos/1/ganador").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"ganadorId":"j1"}"""))
                .andExpect(problema(400));
    }

    // RF-24: ciclo de vida
    @Test
    void iniciarSinMinimoDeInscritosDevuelve409() throws Exception {
        sesionActiva();
        when(torneoService.iniciar("to1")).thenThrow(new ResponseStatusException(CONFLICT,
                "Se necesitan al menos 16 inscritos para iniciar el torneo"));

        mvc.perform(post("/api/torneos/to1/iniciar").with(conToken()))
                .andExpect(problema(409))
                .andExpect(jsonPath("$.detail").value("Se necesitan al menos 16 inscritos para iniciar el torneo"));
    }

    @Test
    void finalizarSinCuerpoCalculaElCampeon() throws Exception {
        sesionActiva();
        when(torneoService.finalizar(eq("to1"), isNull())).thenReturn(torneo(Torneo.Estado.FINALIZADO, "j1"));

        mvc.perform(post("/api/torneos/to1/finalizar").with(conToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("FINALIZADO"))
                .andExpect(jsonPath("$.ganadorId").value("j1"));
        verify(torneoService).finalizar("to1", null);
    }

    @Test
    void finalizarConGanadorIndicado() throws Exception {
        sesionActiva();
        when(torneoService.finalizar("to1", "j2")).thenReturn(torneo(Torneo.Estado.FINALIZADO, "j2"));

        mvc.perform(post("/api/torneos/to1/finalizar").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"ganadorId":"j2"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ganadorId").value("j2"));
    }

    @Test
    void cancelarYEliminar() throws Exception {
        sesionActiva();
        when(torneoService.cancelar("to1")).thenReturn(torneo(Torneo.Estado.CANCELADO, null));

        mvc.perform(post("/api/torneos/to1/cancelar").with(conToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("CANCELADO"));
        mvc.perform(delete("/api/torneos/to1").with(conToken()))
                .andExpect(status().isNoContent());
        verify(torneoService).eliminar("to1");
    }

    // RF-23 / RF-48: tabla de posiciones
    @Test
    void clasificacion() throws Exception {
        when(torneoService.clasificacion("to1")).thenReturn(List.of(
                new PosicionResponse(1, "j1", 1, 1, 0, 0, 1, 3),
                new PosicionResponse(2, "j2", 1, 0, 0, 1, -1, 0)));

        mvc.perform(get("/api/torneos/to1/clasificacion"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].participanteId").value("j1"))
                .andExpect(jsonPath("$[0].puntos").value(3))
                .andExpect(jsonPath("$[1].perdidos").value(1));
    }
}
