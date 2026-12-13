package com.example.gamerest.service;

import com.example.gamerest.dto.RankingEntradaResponse;
import com.example.gamerest.entity.Jugador;
import com.example.gamerest.entity.Partida;
import com.example.gamerest.repository.JugadorRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

// J-02 / RF-36: rankings en vivo de jugadores en conjuntos ordenados de Redis.
// ranking:{videojuego|temporada|torneo}:{id} -> miembro jugadorId, puntaje en
// puntos (3 por victoria, 1 por empate, 0 por derrota, como RF-23).
// Se actualizan cada vez que se guarda una partida FINALIZADA
// (PartidaEventosListener). MongoDB es la fuente de verdad: un ranking se
// puede reconstruir desde las partidas en cualquier momento.
@Service
public class RankingService {

    private static final Logger log = LoggerFactory.getLogger(RankingService.class);

    // Partidas ya sumadas, para no contar dos veces la misma
    static final String PROCESADAS = "ranking:partidas_procesadas";

    public enum Tipo {
        VIDEOJUEGO("videojuegoId"),
        TEMPORADA("temporadaId"),
        TORNEO("torneoId");

        private final String campo;

        Tipo(String campo) {
            this.campo = campo;
        }

        public static Tipo desde(String texto) {
            for (Tipo tipo : values()) {
                if (tipo.name().equalsIgnoreCase(texto)) {
                    return tipo;
                }
            }
            throw new IllegalArgumentException(
                    "Tipo de ranking inválido: " + texto + " (videojuego, temporada o torneo)");
        }
    }

    private final StringRedisTemplate redis;
    private final MongoTemplate mongoTemplate;
    private final JugadorRepository jugadorRepository;

    public RankingService(
            StringRedisTemplate redis,
            MongoTemplate mongoTemplate,
            JugadorRepository jugadorRepository
    ) {
        this.redis = redis;
        this.mongoTemplate = mongoTemplate;
        this.jugadorRepository = jugadorRepository;
    }

    static String clave(Tipo tipo, String id) {
        return "ranking:" + tipo.name().toLowerCase() + ":" + id;
    }

    static int puntos(String resultado) {
        if ("VICTORIA".equalsIgnoreCase(resultado)) {
            return 3;
        }
        if ("EMPATE".equalsIgnoreCase(resultado)) {
            return 1;
        }
        return 0;
    }

    // Sumar una partida finalizada a sus rankings. Nunca lanza: si Redis
    // falla, la partida ya quedó en MongoDB y el ranking se puede reconstruir.
    public void registrarPartida(Partida partida) {
        if (partida.getEstado() != Partida.EstadoPartida.FINALIZADA || partida.getId() == null) {
            return;
        }
        try {
            Long nueva = redis.opsForSet().add(PROCESADAS, partida.getId());
            if (nueva == null || nueva == 0) {
                return;
            }
            for (String clave : claves(partida)) {
                sumar(clave, partida);
            }
        } catch (DataAccessException e) {
            log.warn("Redis no disponible al actualizar rankings de la partida {}: {}",
                    partida.getId(), e.toString());
        }
    }

    private List<String> claves(Partida partida) {
        List<String> claves = new ArrayList<>();
        claves.add(clave(Tipo.VIDEOJUEGO, partida.getVideojuegoId()));
        if (partida.getTemporadaId() != null) {
            claves.add(clave(Tipo.TEMPORADA, partida.getTemporadaId()));
        }
        if (partida.getTorneoId() != null) {
            claves.add(clave(Tipo.TORNEO, partida.getTorneoId()));
        }
        return claves;
    }

    private void sumar(String clave, Partida partida) {
        for (Partida.Participante p : partida.getParticipantes()) {
            if (p.getJugadorId() != null) {
                // ZINCRBY también agrega con 0 puntos a quien perdió: aparece en el ranking
                redis.opsForZSet().incrementScore(clave, p.getJugadorId(), puntos(p.getResultadoIndividual()));
            }
        }
    }

    // Top N del ranking
    public List<RankingEntradaResponse> top(Tipo tipo, String id, int limite) {
        if (limite < 1 || limite > 100) {
            throw new IllegalArgumentException("El límite debe estar entre 1 y 100");
        }
        Set<ZSetOperations.TypedTuple<String>> filas;
        try {
            filas = redis.opsForZSet().reverseRangeWithScores(clave(tipo, id), 0, limite - 1);
        } catch (DataAccessException e) {
            throw noDisponible();
        }
        if (filas == null || filas.isEmpty()) {
            return List.of();
        }

        Map<String, String> alias = alias(filas.stream().map(ZSetOperations.TypedTuple::getValue).toList());
        List<RankingEntradaResponse> respuesta = new ArrayList<>();
        long posicion = 1;
        for (ZSetOperations.TypedTuple<String> fila : filas) {
            respuesta.add(new RankingEntradaResponse(
                    posicion++, fila.getValue(), alias.get(fila.getValue()), puntaje(fila.getScore())));
        }
        return respuesta;
    }

    // Posición de un jugador en el ranking
    public RankingEntradaResponse posicion(Tipo tipo, String id, String jugadorId) {
        Long rango;
        Double puntaje;
        try {
            rango = redis.opsForZSet().reverseRank(clave(tipo, id), jugadorId);
            puntaje = redis.opsForZSet().score(clave(tipo, id), jugadorId);
        } catch (DataAccessException e) {
            throw noDisponible();
        }
        if (rango == null || puntaje == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "El jugador no aparece en este ranking");
        }
        return new RankingEntradaResponse(
                rango + 1, jugadorId, alias(List.of(jugadorId)).get(jugadorId), puntaje(puntaje));
    }

    // Recalcular el ranking desde las partidas finalizadas de MongoDB
    public List<RankingEntradaResponse> reconstruir(Tipo tipo, String id, int limite) {
        List<Partida> partidas = mongoTemplate.find(
                new Query(Criteria.where(tipo.campo).is(id)
                        .and("estado").is(Partida.EstadoPartida.FINALIZADA)),
                Partida.class);

        Map<String, Double> totales = new HashMap<>();
        for (Partida partida : partidas) {
            for (Partida.Participante p : partida.getParticipantes()) {
                if (p.getJugadorId() != null) {
                    totales.merge(p.getJugadorId(), (double) puntos(p.getResultadoIndividual()), Double::sum);
                }
            }
        }

        String clave = clave(tipo, id);
        try {
            redis.delete(clave);
            if (!totales.isEmpty()) {
                Set<ZSetOperations.TypedTuple<String>> filas = totales.entrySet().stream()
                        .map(e -> ZSetOperations.TypedTuple.of(e.getKey(), e.getValue()))
                        .collect(Collectors.toSet());
                redis.opsForZSet().add(clave, filas);
            }
            if (!partidas.isEmpty()) {
                redis.opsForSet().add(PROCESADAS, partidas.stream().map(Partida::getId).toArray(String[]::new));
            }
        } catch (DataAccessException e) {
            throw noDisponible();
        }
        return top(tipo, id, limite);
    }

    private Map<String, String> alias(List<String> ids) {
        return jugadorRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Jugador::getId, Jugador::getAlias, (a, b) -> a));
    }

    private static long puntaje(Double valor) {
        return valor == null ? 0 : Math.round(valor);
    }

    private ResponseStatusException noDisponible() {
        return new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE, "El servicio de rankings no está disponible");
    }
}
