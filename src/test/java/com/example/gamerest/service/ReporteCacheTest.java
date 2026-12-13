package com.example.gamerest.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReporteCacheTest {

    private static final Duration TTL = Duration.ofMinutes(10);

    record Fila(String nombre, long victorias, LocalDateTime fecha) {
    }

    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> valores = mock(ValueOperations.class);
    @SuppressWarnings("unchecked")
    private final SetOperations<String, String> conjuntos = mock(SetOperations.class);
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final JsonMapper mapper = JsonMapper.builder().build();
    private final ReporteCache cache = new ReporteCache(redis, mapper, TTL);
    private final AtomicInteger calculos = new AtomicInteger();

    private final List<Fila> filas = List.of(new Fila("a", 3, LocalDateTime.of(2026, 12, 1, 20, 0)));

    @BeforeEach
    void preparar() {
        when(redis.opsForValue()).thenReturn(valores);
        when(redis.opsForSet()).thenReturn(conjuntos);
    }

    private ReporteCache.Resultado<List<Fila>> obtener() {
        Map<String, Object> parametros = new HashMap<>();
        parametros.put("limite", 5);
        parametros.put("videojuego", null);
        return cache.obtener("top", parametros, Set.of("partidas", "jugadores"),
                new TypeReference<List<Fila>>() { },
                () -> { calculos.incrementAndGet(); return filas; });
    }

    @Test
    void laClaveOrdenaLosParametrosYOmiteLosNulos() {
        Map<String, Object> p = new HashMap<>();
        p.put("temporada", "t1");
        p.put("limite", 10);
        p.put("videojuego", null);
        assertEquals("reporte:top:limite=10&temporada=t1", ReporteCache.clave("top", p));
    }

    @Test
    void sinCacheCalculaGuardaConTtlYRegistraLasColecciones() {
        ReporteCache.Resultado<List<Fila>> r = obtener();

        assertFalse(r.desdeCache());
        assertEquals(1, calculos.get());
        verify(valores).set(eq("reporte:top:limite=5"), anyString(), eq(TTL));
        verify(conjuntos).add("reportes:coleccion:partidas", "reporte:top:limite=5");
        verify(conjuntos).add("reportes:coleccion:jugadores", "reporte:top:limite=5");
    }

    @Test
    void conCacheNoVuelveACalcular() {
        when(valores.get("reporte:top:limite=5")).thenReturn(mapper.writeValueAsString(filas));

        ReporteCache.Resultado<List<Fila>> r = obtener();

        assertTrue(r.desdeCache());
        assertEquals(0, calculos.get());
        assertEquals(filas, r.valor());
    }

    @Test
    void sinRedisCalculaDesdeMongo() {
        when(valores.get(anyString())).thenThrow(new RedisConnectionFailureException("caído"));

        ReporteCache.Resultado<List<Fila>> r = obtener();

        assertFalse(r.desdeCache());
        assertEquals(filas, r.valor());
    }

    @Test
    void invalidarBorraSoloLosReportesDeEsaColeccion() {
        when(conjuntos.members("reportes:coleccion:partidas")).thenReturn(Set.of("reporte:top:limite=5"));

        cache.invalidar("partidas");

        verify(redis).delete(Set.of("reporte:top:limite=5"));
        verify(redis).delete("reportes:coleccion:partidas");
    }

    @Test
    void invalidarUnaColeccionSinReportesNoBorraNada() {
        when(conjuntos.members("reportes:coleccion:logros")).thenReturn(Set.of());

        cache.invalidar("logros");

        verify(redis, never()).delete(Set.of());
    }
}
