package com.example.gamerest.service;

import com.example.gamerest.repository.EquipoRepository;
import com.example.gamerest.repository.JugadorRepository;
import com.example.gamerest.repository.TemporadaRepository;
import com.example.gamerest.repository.VideojuegoRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

// Validaciones de los reportes: se rechazan antes de tocar MongoDB o Redis.
// Los resultados de las agregaciones se comprobaron contra MongoDB de punta
// a punta (ver src/docs/reportes_estado_y_pruebas.md).
class ReporteServiceTest {

    private final JugadorRepository jugadores = mock(JugadorRepository.class);
    private final ReporteService servicio = new ReporteService(
            mock(MongoTemplate.class), mock(ReporteCache.class), jugadores,
            mock(VideojuegoRepository.class), mock(TemporadaRepository.class), mock(EquipoRepository.class));

    @Test
    void limiteEntre1Y100() {
        assertThrows(IllegalArgumentException.class, () -> servicio.topVictorias(0, null, null));
        assertThrows(IllegalArgumentException.class, () -> servicio.juegosPopulares(101, null));
        assertThrows(IllegalArgumentException.class, () -> servicio.mejoresEquipos(-1, null, null));
    }

    @Test
    void idsConFormatoInvalidoSonError400() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> ReporteService.oid("abc", "videojuego"));
        assertEquals("Id de videojuego inválido: abc", e.getMessage());
        assertThrows(IllegalArgumentException.class, () -> ReporteService.oid(null, "temporada"));
    }

    @Test
    void tipoDeRendimientoYCriterioDelClasificador() {
        assertThrows(IllegalArgumentException.class, () -> servicio.rendimientoTemporada(null, "pais", null));
        assertThrows(IllegalArgumentException.class, () -> servicio.clasificadorJugadores("edad"));
        assertThrows(IllegalArgumentException.class, () -> servicio.clasificadorJugadores(null));
    }

    @Test
    void rangoDeFechas() {
        LocalDate hoy = LocalDate.of(2026, 12, 13);
        assertThrows(IllegalArgumentException.class,
                () -> servicio.partidasEntreFechas(hoy, hoy.minusDays(1), null, 0, 20));
        assertThrows(IllegalArgumentException.class,
                () -> servicio.partidasEntreFechas(null, hoy, null, 0, 20));
        assertThrows(IllegalArgumentException.class,
                () -> servicio.partidasEntreFechas(hoy, hoy, null, -1, 20));
        assertThrows(IllegalArgumentException.class,
                () -> servicio.partidasEntreFechas(hoy, hoy, null, 0, 0));
    }

    @Test
    void evolucionDeUnJugadorInexistenteEs404() {
        when(jugadores.findById("x")).thenReturn(Optional.empty());
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> servicio.evolucionJugador("x", null));
        assertEquals(404, e.getStatusCode().value());
    }

    @Test
    void porcentajesConDosDecimalesYSinDividirPorCero() {
        assertEquals(66.67, ReporteService.porcentaje(2, 3));
        assertEquals(0.0, ReporteService.porcentaje(0, 0));
        assertEquals(12.35, ReporteService.redondear(12.345));
    }
}
