package com.example.gamerest.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;
import java.util.stream.Collectors;

// J-06 / RF-40: caché de reportes en Redis.
//   reporte:{nombre}:{parámetros}     -> JSON del resultado, con TTL
//   reportes:coleccion:{colección}    -> claves de los reportes que dependen de ella
//   reportes:colecciones              -> colecciones con reportes en caché
// Cada reporte declara las colecciones de MongoDB que lee. Cuando se guarda o
// borra un documento de una de ellas (ReporteCacheListener), se borran solo
// los reportes afectados; el TTL acota lo que no pase por esos eventos.
// Si Redis falla, el reporte se calcula desde MongoDB igual.
@Component
public class ReporteCache {

    private static final Logger log = LoggerFactory.getLogger(ReporteCache.class);
    private static final String PREFIJO_COLECCION = "reportes:coleccion:";
    private static final String COLECCIONES = "reportes:colecciones";

    private final StringRedisTemplate redis;
    private final JsonMapper mapper;
    private final Duration ttl;

    // Resultado del reporte y si vino de la caché
    public record Resultado<T>(T valor, boolean desdeCache) {
    }

    public ReporteCache(
            StringRedisTemplate redis,
            JsonMapper mapper,
            @Value("${gamerest.reportes.cache-ttl:PT10M}") Duration ttl
    ) {
        this.redis = redis;
        this.mapper = mapper;
        this.ttl = ttl;
    }

    // Clave estable: los parámetros se ordenan y los nulos se omiten
    static String clave(String reporte, Map<String, ?> parametros) {
        String partes = new TreeMap<>(parametros).entrySet().stream()
                .filter(e -> e.getValue() != null)
                .map(e -> e.getKey() + "=" + e.getValue())
                .collect(Collectors.joining("&"));
        return "reporte:" + reporte + ":" + partes;
    }

    public <T> Resultado<T> obtener(
            String reporte,
            Map<String, ?> parametros,
            Set<String> colecciones,
            TypeReference<T> tipo,
            Supplier<T> calcular
    ) {
        String clave = clave(reporte, parametros);
        try {
            String json = redis.opsForValue().get(clave);
            if (json != null) {
                return new Resultado<>(mapper.readValue(json, tipo), true);
            }
        } catch (Exception e) {
            log.warn("Caché de reportes no disponible al leer {}: {}", clave, e.toString());
        }

        T valor = calcular.get();

        try {
            redis.opsForValue().set(clave, mapper.writeValueAsString(valor), ttl);
            for (String coleccion : colecciones) {
                redis.opsForSet().add(PREFIJO_COLECCION + coleccion, clave);
                redis.opsForSet().add(COLECCIONES, coleccion);
            }
        } catch (Exception e) {
            log.warn("Caché de reportes no disponible al guardar {}: {}", clave, e.toString());
        }
        return new Resultado<>(valor, false);
    }

    // Borrar los reportes que leen esta colección
    public void invalidar(String coleccion) {
        try {
            String indice = PREFIJO_COLECCION + coleccion;
            Set<String> claves = redis.opsForSet().members(indice);
            if (claves != null && !claves.isEmpty()) {
                redis.delete(claves);
            }
            redis.delete(indice);
        } catch (Exception e) {
            log.warn("Caché de reportes no disponible al invalidar {}: {}", coleccion, e.toString());
        }
    }

    // Borrar toda la caché de reportes
    public long invalidarTodo() {
        try {
            Set<String> colecciones = redis.opsForSet().members(COLECCIONES);
            long borradas = 0;
            if (colecciones != null) {
                for (String coleccion : colecciones) {
                    Set<String> claves = redis.opsForSet().members(PREFIJO_COLECCION + coleccion);
                    if (claves != null && !claves.isEmpty()) {
                        Long n = redis.delete(claves);
                        borradas += n == null ? 0 : n;
                    }
                    redis.delete(PREFIJO_COLECCION + coleccion);
                }
            }
            redis.delete(COLECCIONES);
            return borradas;
        } catch (Exception e) {
            log.warn("Caché de reportes no disponible al vaciarla: {}", e.toString());
            return 0;
        }
    }
}
