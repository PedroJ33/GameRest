package com.example.gamerest.service;

import com.example.gamerest.dto.SesionResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SesionServiceTest {

    private static final Duration DURACION = Duration.ofMinutes(30);

    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> valores = mock(ValueOperations.class);
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final JwtService jwtService = new JwtService();
    private final SesionService servicio = new SesionService(redis, jwtService, DURACION);

    private String token;
    private String clave;

    @BeforeEach
    void preparar() {
        when(redis.opsForValue()).thenReturn(valores);
        token = jwtService.generarToken("j1", "j1@correo.com");
        clave = "sesion:" + jwtService.extraerSesionId(token);
    }

    @Test
    void cadaTokenTieneSuPropiaSesion() {
        String otro = jwtService.generarToken("j1", "j1@correo.com");
        assertFalse(jwtService.extraerSesionId(token).equals(jwtService.extraerSesionId(otro)));
    }

    @Test
    void abrirGuardaElJugadorConExpiracion() {
        servicio.abrir(token);
        verify(valores).set(clave, "j1", DURACION);
    }

    @Test
    void activaSoloSiLaClaveExisteYEsDelMismoJugador() {
        when(valores.get(clave)).thenReturn("j1");
        assertTrue(servicio.estaActiva(token));

        when(valores.get(clave)).thenReturn(null);
        assertFalse(servicio.estaActiva(token));

        when(valores.get(clave)).thenReturn("otro");
        assertFalse(servicio.estaActiva(token));
    }

    @Test
    void cerrarBorraLaClave() {
        servicio.cerrar(token);
        verify(redis).delete(clave);
    }

    @Test
    void consultarDevuelveElTiempoRestante() {
        when(redis.getExpire(clave)).thenReturn(120L);

        SesionResponse sesion = servicio.consultar(token);

        assertEquals("j1", sesion.jugadorId());
        assertEquals(120L, sesion.expiraEnSegundos());
    }

    @Test
    void sesionVencidaAlConsultarDevuelve401() {
        when(redis.getExpire(clave)).thenReturn(-2L);
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> servicio.consultar(token));
        assertEquals(401, e.getStatusCode().value());
    }

    @Test
    void sinRedisDevuelve503() {
        when(valores.get(clave)).thenThrow(new RedisConnectionFailureException("caído"));
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> servicio.estaActiva(token));
        assertEquals(503, e.getStatusCode().value());
    }
}
