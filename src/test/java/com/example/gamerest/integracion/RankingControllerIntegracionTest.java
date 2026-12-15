package com.example.gamerest.integracion;

import com.example.gamerest.controller.RankingController;
import com.example.gamerest.dto.RankingEntradaResponse;
import com.example.gamerest.service.RankingService;
import com.example.gamerest.service.RankingService.Tipo;
import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// J-18: RF-36 (rankings en vivo) en la capa web
@WebMvcTest(RankingController.class)
class RankingControllerIntegracionTest extends ApiWebTest {

    @MockitoBean
    RankingService rankingService;

    private static final List<RankingEntradaResponse> TOP = List.of(
            new RankingEntradaResponse(1, "j1", "QA-Uno", 9),
            new RankingEntradaResponse(2, "j2", "QA-Dos", 3));

    @Test
    void topPorCadaTipoConLimitePorDefecto() throws Exception {
        when(rankingService.top(Tipo.VIDEOJUEGO, "v1", 10)).thenReturn(TOP);

        mvc.perform(get("/api/rankings/videojuego/v1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].posicion").value(1))
                .andExpect(jsonPath("$[0].alias").value("QA-Uno"))
                .andExpect(jsonPath("$[0].puntos").value(9));

        // El tipo no distingue mayúsculas
        mvc.perform(get("/api/rankings/TEMPORADA/t1").param("limite", "3")).andExpect(status().isOk());
        mvc.perform(get("/api/rankings/torneo/to1")).andExpect(status().isOk());
        verify(rankingService).top(Tipo.TEMPORADA, "t1", 3);
        verify(rankingService).top(Tipo.TORNEO, "to1", 10);
    }

    @Test
    void tipoDesconocidoDevuelve400() throws Exception {
        mvc.perform(get("/api/rankings/pais/co"))
                .andExpect(problema(400))
                .andExpect(jsonPath("$.detail").value("Tipo de ranking inválido: pais (videojuego, temporada o torneo)"));
        verifyNoInteractions(rankingService);
    }

    @Test
    void limiteFueraDeRangoDevuelve400() throws Exception {
        when(rankingService.top(any(), anyString(), anyInt()))
                .thenThrow(new IllegalArgumentException("El límite debe estar entre 1 y 100"));

        mvc.perform(get("/api/rankings/videojuego/v1").param("limite", "0")).andExpect(problema(400));
        mvc.perform(get("/api/rankings/videojuego/v1").param("limite", "diez")).andExpect(problema(400));
    }

    @Test
    void posicionDeUnJugador() throws Exception {
        when(rankingService.posicion(Tipo.VIDEOJUEGO, "v1", "j2")).thenReturn(TOP.get(1));
        when(rankingService.posicion(Tipo.VIDEOJUEGO, "v1", "nadie")).thenThrow(
                new ResponseStatusException(HttpStatus.NOT_FOUND, "El jugador no aparece en este ranking"));

        mvc.perform(get("/api/rankings/videojuego/v1/jugadores/j2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.posicion").value(2));
        mvc.perform(get("/api/rankings/videojuego/v1/jugadores/nadie")).andExpect(problema(404));
    }

    @Test
    void reconstruirExigeSesion() throws Exception {
        mvc.perform(post("/api/rankings/videojuego/v1/reconstruir")).andExpect(problema(401));
        verifyNoInteractions(rankingService);

        sesionActiva();
        when(rankingService.reconstruir(Tipo.VIDEOJUEGO, "v1", 10)).thenReturn(TOP);
        mvc.perform(post("/api/rankings/videojuego/v1/reconstruir").with(conToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void redisCaidoDevuelve503() throws Exception {
        when(rankingService.top(Tipo.VIDEOJUEGO, "v1", 10)).thenThrow(new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE, "El servicio de rankings no está disponible"));

        mvc.perform(get("/api/rankings/videojuego/v1")).andExpect(problema(503));
    }
}
