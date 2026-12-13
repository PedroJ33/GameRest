package com.example.gamerest.service;

import com.example.gamerest.dto.FinalizarPartidaEnCursoRequest;
import com.example.gamerest.dto.PartidaEnCursoRequest;
import com.example.gamerest.dto.PartidaEnCursoResponse;
import com.example.gamerest.dto.PartidaRequest;
import com.example.gamerest.entity.Partida;
import com.example.gamerest.entity.Videojuego;
import com.example.gamerest.repository.JugadorRepository;
import com.example.gamerest.repository.VideojuegoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PartidaEnCursoServiceTest {

    private static final Duration TTL = Duration.ofHours(6);
    private static final Instant AHORA = Instant.parse("2026-12-13T20:00:00Z");

    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> valores = mock(ValueOperations.class);
    @SuppressWarnings("unchecked")
    private final SetOperations<String, String> conjuntos = mock(SetOperations.class);
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final VideojuegoRepository videojuegos = mock(VideojuegoRepository.class);
    private final JugadorRepository jugadores = mock(JugadorRepository.class);
    private final PartidaService partidaService = mock(PartidaService.class);
    private final PartidaEnCursoService servicio = new PartidaEnCursoService(
            redis, videojuegos, jugadores, partidaService, TTL, Clock.fixed(AHORA, ZoneOffset.UTC));

    @BeforeEach
    void preparar() {
        when(redis.opsForValue()).thenReturn(valores);
        when(redis.opsForSet()).thenReturn(conjuntos);
        Videojuego v = new Videojuego();
        v.setId("v1");
        v.setModos(List.of("1v1"));
        when(videojuegos.findById("v1")).thenReturn(Optional.of(v));
        when(jugadores.existsById(anyString())).thenReturn(true);
    }

    private PartidaEnCursoRequest solicitud(String... ids) {
        return new PartidaEnCursoRequest("v1", null, null, "1v1", "Mapa",
                java.util.Arrays.stream(ids).map(id -> new PartidaEnCursoRequest.Participante(id, null, null)).toList());
    }

    @Test
    void iniciarGuardaConTtlYReservaALosJugadores() {
        when(valores.setIfAbsent(anyString(), anyString(), eq(TTL))).thenReturn(true);

        PartidaEnCursoResponse r = servicio.iniciar(solicitud("a", "b"));

        verify(valores).set(eq(PartidaEnCursoService.clave(r.id())), anyString(), eq(TTL));
        verify(conjuntos).add("partidas_en_curso", r.id());
        verify(valores).setIfAbsent(PartidaEnCursoService.claveJugador("a"), r.id(), TTL);
        assertEquals(0, r.tiempoTranscurridoSegundos());
    }

    @Test
    void jugadorOcupadoDevuelve409YLiberaALosYaReservados() {
        when(valores.setIfAbsent(eq(PartidaEnCursoService.claveJugador("a")), anyString(), eq(TTL))).thenReturn(true);
        when(valores.setIfAbsent(eq(PartidaEnCursoService.claveJugador("b")), anyString(), eq(TTL))).thenReturn(false);

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> servicio.iniciar(solicitud("a", "b")));

        assertEquals(409, e.getStatusCode().value());
        verify(redis).delete(PartidaEnCursoService.claveJugador("a"));
        verify(valores, never()).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    void jugadorRepetidoOModoInvalidoSeRechazan() {
        assertThrows(IllegalArgumentException.class, () -> servicio.iniciar(solicitud("a", "a")));
        assertThrows(IllegalArgumentException.class, () -> servicio.iniciar(
                new PartidaEnCursoRequest("v1", null, null, "Battle Royale", null,
                        List.of(new PartidaEnCursoRequest.Participante("a", null, null),
                                new PartidaEnCursoRequest.Participante("b", null, null)))));
    }

    @Test
    void consultarUnaPartidaInexistenteDevuelve404() {
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> servicio.consultar("x"));
        assertEquals(404, e.getStatusCode().value());
    }

    @Test
    void finalizarLaRegistraEnMongoConElTiempoTranscurridoYLaBorraDeRedis() {
        long inicio = AHORA.minusSeconds(25 * 60 + 10).toEpochMilli();
        when(valores.get(PartidaEnCursoService.clave("p1"))).thenReturn(
                "{\"id\":\"p1\",\"videojuegoId\":\"v1\",\"modo\":\"1v1\",\"mapa\":\"M\",\"inicioEpochMs\":" + inicio
                        + ",\"participantes\":[{\"jugadorId\":\"a\"},{\"jugadorId\":\"b\"}],\"marcador\":{}}");

        servicio.finalizar("p1", new FinalizarPartidaEnCursoRequest("VICTORIA", null, null, List.of(
                new FinalizarPartidaEnCursoRequest.Resultado("a", "VICTORIA", Map.of("bajas", 9)),
                new FinalizarPartidaEnCursoRequest.Resultado("b", "DERROTA", Map.of("bajas", 2)))));

        ArgumentCaptor<PartidaRequest> enviada = ArgumentCaptor.forClass(PartidaRequest.class);
        verify(partidaService).crearPartida(enviada.capture());
        assertEquals(Partida.EstadoPartida.FINALIZADA, enviada.getValue().estado());
        assertEquals(26, enviada.getValue().duracionMinutos());
        assertEquals("M", enviada.getValue().mapa());
        assertEquals("VICTORIA", enviada.getValue().participantes().get(0).resultadoIndividual());
        verify(redis).delete(PartidaEnCursoService.clave("p1"));
        verify(redis).delete(PartidaEnCursoService.claveJugador("b"));
    }

    @Test
    void finalizarExigeElResultadoDeTodosLosJugadores() {
        when(valores.get(PartidaEnCursoService.clave("p1"))).thenReturn(
                "{\"id\":\"p1\",\"videojuegoId\":\"v1\",\"modo\":\"1v1\",\"inicioEpochMs\":0,"
                        + "\"participantes\":[{\"jugadorId\":\"a\"},{\"jugadorId\":\"b\"}],\"marcador\":{}}");

        assertThrows(IllegalArgumentException.class, () -> servicio.finalizar("p1",
                new FinalizarPartidaEnCursoRequest("VICTORIA", null, null, List.of(
                        new FinalizarPartidaEnCursoRequest.Resultado("a", "VICTORIA", null)))));
        verify(partidaService, never()).crearPartida(any());
    }
}
