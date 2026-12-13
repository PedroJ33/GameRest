package com.example.gamerest.service;

import com.example.gamerest.entity.Partida;
import com.example.gamerest.repository.JugadorRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RankingServiceTest {

    @SuppressWarnings("unchecked")
    private final SetOperations<String, String> conjuntos = mock(SetOperations.class);
    @SuppressWarnings("unchecked")
    private final ZSetOperations<String, String> ordenados = mock(ZSetOperations.class);
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final RankingService servicio = new RankingService(
            redis, mock(MongoTemplate.class), mock(JugadorRepository.class));

    @BeforeEach
    void preparar() {
        when(redis.opsForSet()).thenReturn(conjuntos);
        when(redis.opsForZSet()).thenReturn(ordenados);
    }

    private Partida partida(Partida.EstadoPartida estado) {
        Partida p = new Partida();
        p.setId("p1");
        p.setVideojuegoId("v1");
        p.setTemporadaId("t1");
        p.setEstado(estado);
        p.setParticipantes(List.of(participante("a", "VICTORIA"), participante("b", "DERROTA")));
        return p;
    }

    private Partida.Participante participante(String jugadorId, String resultado) {
        Partida.Participante p = new Partida.Participante();
        p.setJugadorId(jugadorId);
        p.setResultadoIndividual(resultado);
        return p;
    }

    @Test
    void puntosComoLaClasificacion() {
        assertEquals(3, RankingService.puntos("VICTORIA"));
        assertEquals(1, RankingService.puntos("empate"));
        assertEquals(0, RankingService.puntos("DERROTA"));
    }

    @Test
    void partidaFinalizadaSumaAlVideojuegoYALaTemporada() {
        when(conjuntos.add(RankingService.PROCESADAS, "p1")).thenReturn(1L);

        servicio.registrarPartida(partida(Partida.EstadoPartida.FINALIZADA));

        verify(ordenados).incrementScore("ranking:videojuego:v1", "a", 3);
        verify(ordenados).incrementScore("ranking:videojuego:v1", "b", 0);
        verify(ordenados).incrementScore("ranking:temporada:t1", "a", 3);
        verify(ordenados, never()).incrementScore(org.mockito.ArgumentMatchers.startsWith("ranking:torneo"),
                anyString(), anyDouble());
    }

    @Test
    void partidaDeTorneoSumaTambienAlTorneo() {
        when(conjuntos.add(RankingService.PROCESADAS, "p1")).thenReturn(1L);
        Partida p = partida(Partida.EstadoPartida.FINALIZADA);
        p.setTorneoId("x1");

        servicio.registrarPartida(p);

        verify(ordenados).incrementScore("ranking:torneo:x1", "a", 3);
    }

    @Test
    void unaPartidaYaProcesadaNoSeCuentaDosVeces() {
        when(conjuntos.add(RankingService.PROCESADAS, "p1")).thenReturn(0L);

        servicio.registrarPartida(partida(Partida.EstadoPartida.FINALIZADA));

        verify(ordenados, never()).incrementScore(anyString(), anyString(), anyDouble());
    }

    @Test
    void partidaEnCursoOCanceladaNoCuenta() {
        servicio.registrarPartida(partida(Partida.EstadoPartida.EN_CURSO));
        servicio.registrarPartida(partida(Partida.EstadoPartida.CANCELADA));

        verify(conjuntos, never()).add(anyString(), anyString());
    }

    @Test
    void sinRedisLaPartidaSeGuardaIgual() {
        when(conjuntos.add(RankingService.PROCESADAS, "p1"))
                .thenThrow(new RedisConnectionFailureException("caído"));

        assertDoesNotThrow(() -> servicio.registrarPartida(partida(Partida.EstadoPartida.FINALIZADA)));
    }

    @Test
    void tipoYLimiteSeValidan() {
        assertEquals(RankingService.Tipo.TORNEO, RankingService.Tipo.desde("torneo"));
        assertThrows(IllegalArgumentException.class, () -> RankingService.Tipo.desde("pais"));
        assertThrows(IllegalArgumentException.class,
                () -> servicio.top(RankingService.Tipo.VIDEOJUEGO, "v1", 0));
    }
}
