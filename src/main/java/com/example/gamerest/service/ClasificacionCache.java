package com.example.gamerest.service;

import com.example.gamerest.dto.PosicionResponse;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

// Copia de la clasificación de cada torneo en Redis (D-06).
// MongoDB sigue siendo la fuente de verdad: si Redis falla, se ignora el
// error y la clasificación se calcula desde MongoDB. El TTL acota cualquier
// copia vieja que quede por una carrera entre lectura e invalidación.
@Component
public class ClasificacionCache {

    private static final Logger log = LoggerFactory.getLogger(ClasificacionCache.class);
    private static final Duration TTL = Duration.ofMinutes(5);

    private final StringRedisTemplate redis;
    private final ObjectMapper mapper = new ObjectMapper();

    public ClasificacionCache(StringRedisTemplate redis) {
        this.redis = redis;
    }

    private String clave(String torneoId) {
        return "torneo:" + torneoId + ":clasificacion";
    }

    public Optional<List<PosicionResponse>> leer(String torneoId) {
        try {
            String json = redis.opsForValue().get(clave(torneoId));
            if (json == null) {
                return Optional.empty();
            }
            return Optional.of(mapper.readValue(
                    json, new TypeReference<List<PosicionResponse>>() { }));
        } catch (Exception e) {
            log.warn("Redis no disponible al leer la clasificación: {}", e.toString());
            return Optional.empty();
        }
    }

    public void guardar(String torneoId, List<PosicionResponse> tabla) {
        try {
            redis.opsForValue().set(
                    clave(torneoId), mapper.writeValueAsString(tabla), TTL);
        } catch (Exception e) {
            log.warn("Redis no disponible al guardar la clasificación: {}", e.toString());
        }
    }

    public void invalidar(String torneoId) {
        try {
            redis.delete(clave(torneoId));
        } catch (Exception e) {
            log.warn("Redis no disponible al invalidar la clasificación: {}", e.toString());
        }
    }
}
