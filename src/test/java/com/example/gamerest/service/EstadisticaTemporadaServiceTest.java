package com.example.gamerest.service;

import com.example.gamerest.entity.EstadisticaTemporada;
import com.example.gamerest.entity.Jugador;
import com.example.gamerest.entity.Partida;
import com.example.gamerest.entity.Temporada;
import com.example.gamerest.repository.EstadisticaTemporadaRepository;
import com.example.gamerest.repository.JugadorRepository;
import com.example.gamerest.repository.PartidaRepository;
import com.example.gamerest.repository.TemporadaRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EstadisticaTemporadaServiceTest {

    private final EstadisticaTemporadaRepository estadisticaRepository = mock(EstadisticaTemporadaRepository.class);
    private final TemporadaRepository temporadaRepository = mock(TemporadaRepository.class);
    private final PartidaRepository partidaRepository = mock(PartidaRepository.class);
    private final JugadorRepository jugadorRepository = mock(JugadorRepository.class);
    private final EstadisticaTemporadaService service = new EstadisticaTemporadaService(
            estadisticaRepository, temporadaRepository, partidaRepository, jugadorRepository);

    private void temporada(Temporada.EstadoTemporada estado) {
        Temporada t = new Temporada();
        t.setEstado(estado);
        when(temporadaRepository.findById("t1")).thenReturn(Optional.of(t));
    }

    private EstadisticaTemporada registrar(EstadisticaTemporada existente, String resultado, Map<String, Object> metricas) {
        when(estadisticaRepository.findByTemporadaIdAndJugadorIdAndVideojuegoId("t1", "j1", "v1"))
                .thenReturn(Optional.ofNullable(existente));
        when(estadisticaRepository.save(any(EstadisticaTemporada.class))).thenAnswer(i -> i.getArgument(0));
        return service.registrarResultadoPartida("t1", "j1", "v1", resultado, 120.0, metricas);
    }

    @Test
    void victoriaSumaPartidaYVictoria() {
        temporada(Temporada.EstadoTemporada.ACTIVA);
        EstadisticaTemporada e = registrar(null, "VICTORIA", Map.of("bajas", 10));
        assertEquals(1, e.getPartidasJugadas());
        assertEquals(1, e.getVictorias());
        assertEquals(0, e.getDerrotas());
        assertEquals(100.0, e.getPorcentajeVictorias());
        assertEquals(120.0, e.getPuntajeHabilidad());
        assertEquals(10.0, e.getMetricasPromedio().get("bajas"));
    }

    @Test
    void empateCuentaComoPartidaPeroNoComoDerrota() {
        temporada(Temporada.EstadoTemporada.ACTIVA);
        EstadisticaTemporada e = registrar(null, "EMPATE", null);
        assertEquals(1, e.getPartidasJugadas());
        assertEquals(0, e.getVictorias());
        assertEquals(0, e.getDerrotas());
        assertEquals(0.0, e.getPorcentajeVictorias());
    }

    @Test
    void promediaSoloMetricasNumericas() {
        temporada(Temporada.EstadoTemporada.ACTIVA);
        EstadisticaTemporada previa = new EstadisticaTemporada();
        previa.setPartidasJugadas(1);
        previa.setVictorias(1);
        previa.setMetricasPromedio(new HashMap<>(Map.of("bajas", 10.0)));

        Map<String, Object> metricas = new HashMap<>();
        metricas.put("bajas", 20);
        metricas.put("tiempo_posesion", "00:02:10");
        EstadisticaTemporada e = registrar(previa, "DERROTA", metricas);

        assertEquals(2, e.getPartidasJugadas());
        assertEquals(1, e.getDerrotas());
        assertEquals(50.0, e.getPorcentajeVictorias());
        assertEquals(15.0, e.getMetricasPromedio().get("bajas"));
        assertEquals(false, e.getMetricasPromedio().containsKey("tiempo_posesion"));
    }

    @Test
    void temporadaCerradaNoAdmiteEstadisticas() {
        temporada(Temporada.EstadoTemporada.FINALIZADA);
        assertThrows(IllegalArgumentException.class,
                () -> service.registrarResultadoPartida("t1", "j1", "v1", "VICTORIA", null, null));
        verify(estadisticaRepository, never()).save(any());
    }

    @Test
    void rellenarCreaLosFaltantesYNoTocaLosExistentes() {
        EstadisticaTemporada existente = new EstadisticaTemporada();
        existente.setTemporadaId("t1");
        existente.setJugadorId("j2");
        existente.setVideojuegoId("v1");
        when(estadisticaRepository.findAll()).thenReturn(List.of(existente));

        Jugador j1 = new Jugador();
        j1.setId("j1");
        j1.getEstadisticas().setPuntajeHabilidad(90.0);
        when(jugadorRepository.findAll()).thenReturn(List.of(j1));

        when(partidaRepository.findByEstado(Partida.EstadoPartida.FINALIZADA)).thenReturn(List.of(
                partida("2026-11-02T20:00:00", "j1", "VICTORIA", "j2", "DERROTA"),
                partida("2026-11-01T20:00:00", "j1", "DERROTA", "j2", "VICTORIA")));
        when(estadisticaRepository.findByTemporadaIdAndJugadorIdAndVideojuegoId("t1", "j1", "v1"))
                .thenReturn(Optional.empty());
        when(estadisticaRepository.save(any(EstadisticaTemporada.class))).thenAnswer(i -> i.getArgument(0));

        int creados = service.rellenarFaltantes();

        assertEquals(1, creados);
        // solo j1 se acumula (2 partidas); j2 ya tenía registro y no se modifica
        verify(estadisticaRepository, times(2)).save(any(EstadisticaTemporada.class));
        verify(estadisticaRepository, never()).findByTemporadaIdAndJugadorIdAndVideojuegoId("t1", "j2", "v1");
    }

    private Partida partida(String fecha, String a, String resA, String b, String resB) {
        Partida p = new Partida();
        p.setTemporadaId("t1");
        p.setVideojuegoId("v1");
        p.setFecha(LocalDateTime.parse(fecha));
        p.setEstado(Partida.EstadoPartida.FINALIZADA);
        p.setParticipantes(List.of(participante(a, resA), participante(b, resB)));
        return p;
    }

    private Partida.Participante participante(String jugadorId, String resultado) {
        Partida.Participante p = new Partida.Participante();
        p.setJugadorId(jugadorId);
        p.setResultadoIndividual(resultado);
        return p;
    }
}
