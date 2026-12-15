package com.example.gamerest.integracion;

import com.example.gamerest.controller.EvolucionController;
import com.example.gamerest.controller.ReporteController;
import com.example.gamerest.dto.ReporteResponse;
import com.example.gamerest.service.ReporteCache;
import com.example.gamerest.service.ReporteService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// J-18: RF-40 (cabecera X-Cache) y RF-41 a RF-47, RF-49 en la capa web
@WebMvcTest({ReporteController.class, EvolucionController.class})
class ReporteControllerIntegracionTest extends ApiWebTest {

    @MockitoBean
    ReporteService servicio;

    @MockitoBean
    ReporteCache cache;

    private static <T> ReporteCache.Resultado<T> miss(T valor) {
        return new ReporteCache.Resultado<>(valor, false);
    }

    private static <T> ReporteCache.Resultado<T> hit(T valor) {
        return new ReporteCache.Resultado<>(valor, true);
    }

    // RF-41 y RF-40: MISS al calcular, HIT al leer de Redis
    @Test
    void topVictoriasIndicaSiVinoDeLaCache() throws Exception {
        List<ReporteResponse.TopVictorias> top = List.of(
                new ReporteResponse.TopVictorias(1, "j1", "QA-Uno", "CO", 4, 3, 0, 1, 75.0));
        when(servicio.topVictorias(5, "v1", null)).thenReturn(miss(top), hit(top));

        mvc.perform(get("/api/reportes/top-victorias").param("limite", "5").param("videojuego", "v1"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Cache", "MISS"))
                .andExpect(jsonPath("$[0].porcentajeVictorias").value(75.0));
        mvc.perform(get("/api/reportes/top-victorias").param("limite", "5").param("videojuego", "v1"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Cache", "HIT"));
    }

    @Test
    void reportesConSusParametrosPorDefecto() throws Exception {
        when(servicio.juegosPopulares(10, null)).thenReturn(miss(List.of()));
        when(servicio.rendimientoTemporada(null, "jugador", null)).thenReturn(miss(List.of()));
        when(servicio.mejoresEquipos(10, null, null)).thenReturn(miss(List.of()));
        when(servicio.estadisticasGenero(null)).thenReturn(miss(List.of()));
        when(servicio.clasificadorJugadores("pais")).thenReturn(miss(List.of()));
        when(servicio.evolucionJugador("j1", null)).thenReturn(miss(
                new ReporteResponse.Evolucion("j1", "QA-Uno", null, List.of())));

        mvc.perform(get("/api/reportes/juegos-populares"))                       // RF-42
                .andExpect(status().isOk()).andExpect(header().string("X-Cache", "MISS"));
        mvc.perform(get("/api/reportes/rendimiento-temporada"))                  // RF-43
                .andExpect(status().isOk()).andExpect(header().exists("X-Cache"));
        mvc.perform(get("/api/reportes/mejores-equipos"))                        // RF-44
                .andExpect(status().isOk()).andExpect(header().exists("X-Cache"));
        mvc.perform(get("/api/reportes/estadisticas-genero"))                    // RF-45
                .andExpect(status().isOk()).andExpect(header().exists("X-Cache"));
        mvc.perform(get("/api/reportes/clasificador-jugadores").param("criterio", "pais")) // RF-49
                .andExpect(status().isOk()).andExpect(header().exists("X-Cache"));
        mvc.perform(get("/api/jugadores/j1/evolucion"))                          // RF-47
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Cache"))
                .andExpect(jsonPath("$.alias").value("QA-Uno"));
    }

    // RF-46
    @Test
    void partidasEntreFechasConvierteLasFechasISO() throws Exception {
        when(servicio.partidasEntreFechas(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 15), null, 0, 20))
                .thenReturn(miss(new ReporteResponse.Pagina<>(List.of(), 0, 20, 0, 0)));

        mvc.perform(get("/api/reportes/partidas").param("desde", "2026-12-01").param("hasta", "2026-12-15"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tamano").value(20));
    }

    @Test
    void partidasSinFechasOConFormatoInvalidoDevuelve400() throws Exception {
        mvc.perform(get("/api/reportes/partidas")).andExpect(problema(400));
        mvc.perform(get("/api/reportes/partidas").param("desde", "15/12/2026").param("hasta", "2026-12-15"))
                .andExpect(problema(400));
        verifyNoInteractions(servicio);
    }

    @Test
    void desdePosteriorAHastaDevuelve400() throws Exception {
        when(servicio.partidasEntreFechas(any(), any(), isNull(), anyInt(), anyInt()))
                .thenThrow(new IllegalArgumentException("La fecha desde debe ser anterior o igual a hasta"));

        mvc.perform(get("/api/reportes/partidas").param("desde", "2026-12-15").param("hasta", "2026-12-01"))
                .andExpect(problema(400))
                .andExpect(jsonPath("$.detail").value("La fecha desde debe ser anterior o igual a hasta"));
    }

    @Test
    void parametrosInvalidosDevuelven400() throws Exception {
        when(servicio.clasificadorJugadores("color")).thenThrow(new IllegalArgumentException(
                "Criterio inválido: use pais, plataforma, genero, nivel o habilidad"));
        when(servicio.rendimientoTemporada(isNull(), eq("pais"), isNull()))
                .thenThrow(new IllegalArgumentException("El tipo debe ser jugador o equipo"));

        mvc.perform(get("/api/reportes/clasificador-jugadores")).andExpect(problema(400));
        mvc.perform(get("/api/reportes/clasificador-jugadores").param("criterio", "color"))
                .andExpect(problema(400));
        mvc.perform(get("/api/reportes/rendimiento-temporada").param("tipo", "pais"))
                .andExpect(problema(400));
        mvc.perform(get("/api/reportes/top-victorias").param("limite", "muchos"))
                .andExpect(problema(400));
    }

    // RF-40: vaciar la caché exige sesión
    @Test
    void vaciarCacheExigeSesion() throws Exception {
        mvc.perform(delete("/api/reportes/cache")).andExpect(problema(401));
        verifyNoInteractions(cache);

        sesionActiva();
        when(cache.invalidarTodo()).thenReturn(7L);
        mvc.perform(delete("/api/reportes/cache").with(conToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reportesBorrados").value(7));
        verify(cache).invalidarTodo();
    }
}
