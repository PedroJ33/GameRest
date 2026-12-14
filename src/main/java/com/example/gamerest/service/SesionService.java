package com.example.gamerest.service;

import com.example.gamerest.dto.SesionResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;

// J-04 / RF-38: sesiones activas en Redis con expiración.
// Clave sesion:{jti} -> id del jugador, con TTL. Al iniciar sesión se crea,
// al cerrar sesión se borra y, si nadie la cierra, Redis la elimina al vencer.
// Un token con firma válida pero sin sesión en Redis no se acepta.
@Service
public class SesionService {

    private static final String PREFIJO = "sesion:";

    private final StringRedisTemplate redis;
    private final JwtService jwtService;
    private final Duration duracion;

    public SesionService(
            StringRedisTemplate redis,
            JwtService jwtService,
            @Value("${gamerest.sesion.duracion:PT24H}") Duration duracion
    ) {
        this.redis = redis;
        this.jwtService = jwtService;
        this.duracion = duracion;
    }

    private String clave(String sesionId) {
        return PREFIJO + sesionId;
    }

    // Registrar la sesión de un token recién emitido
    public void abrir(String token) {
        String sesionId = jwtService.extraerSesionId(token);
        String jugadorId = jwtService.extraerJugadorId(token);
        try {
            redis.opsForValue().set(clave(sesionId), jugadorId, duracion);
        } catch (DataAccessException e) {
            throw noDisponible();
        }
    }

    // La sesión existe y pertenece al jugador del token
    public boolean estaActiva(String token) {
        String sesionId = jwtService.extraerSesionId(token);
        if (sesionId == null) {
            return false;
        }
        try {
            String jugadorId = redis.opsForValue().get(clave(sesionId));
            return jugadorId != null && jugadorId.equals(jwtService.extraerJugadorId(token));
        } catch (DataAccessException e) {
            throw noDisponible();
        }
    }

    // Cerrar sesión: el token deja de servir aunque su firma siga vigente
    public void cerrar(String token) {
        try {
            redis.delete(clave(jwtService.extraerSesionId(token)));
        } catch (DataAccessException e) {
            throw noDisponible();
        }
    }

    // Datos de la sesión, con los segundos que le quedan antes de expirar
    public SesionResponse consultar(String token) {
        String sesionId = jwtService.extraerSesionId(token);
        try {
            Long segundos = redis.getExpire(clave(sesionId));
            if (segundos == null || segundos < 0) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "La sesión expiró");
            }
            return new SesionResponse(sesionId, jwtService.extraerJugadorId(token), segundos);
        } catch (DataAccessException e) {
            throw noDisponible();
        }
    }

    private ResponseStatusException noDisponible() {
        return new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE, "El servicio de sesiones no está disponible");
    }
}
