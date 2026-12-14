package com.example.gamerest.service;

import com.example.gamerest.dto.FinalizarPartidaEnCursoRequest;
import com.example.gamerest.dto.MarcadorRequest;
import com.example.gamerest.dto.PartidaEnCursoRequest;
import com.example.gamerest.dto.PartidaEnCursoResponse;
import com.example.gamerest.dto.PartidaRequest;
import com.example.gamerest.dto.PartidaResponse;
import com.example.gamerest.entity.Partida;
import com.example.gamerest.entity.Videojuego;
import com.example.gamerest.repository.JugadorRepository;
import com.example.gamerest.repository.VideojuegoRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

// J-03 / RF-37: partidas que se están jugando, guardadas solo en Redis.
//   partida_en_curso:{id}               -> JSON de la partida (con TTL)
//   partidas_en_curso                   -> conjunto con los ids activos
//   jugador:{jugadorId}:partida_en_curso -> id de su partida (un jugador no
//                                          puede estar en dos a la vez)
// Al finalizar, la partida pasa por PartidaService.crearPartida (todas sus
// validaciones) y queda en MongoDB como FINALIZADA; luego se borra de Redis.
// El TTL limpia las partidas abandonadas que nadie cierra.
@Service
public class PartidaEnCursoService {

    private static final String INDICE = "partidas_en_curso";

    private final StringRedisTemplate redis;
    private final VideojuegoRepository videojuegoRepository;
    private final JugadorRepository jugadorRepository;
    private final PartidaService partidaService;
    private final Duration ttl;
    private final Clock reloj;
    private final ObjectMapper mapper = new ObjectMapper();

    // Forma en que se guarda en Redis (fechas como epoch para no depender de jsr310)
    record Guardada(
            String id,
            String videojuegoId,
            String temporadaId,
            String torneoId,
            String modo,
            String mapa,
            long inicioEpochMs,
            List<PartidaEnCursoRequest.Participante> participantes,
            Map<String, Object> marcador
    ) {
    }

    public PartidaEnCursoService(
            StringRedisTemplate redis,
            VideojuegoRepository videojuegoRepository,
            JugadorRepository jugadorRepository,
            PartidaService partidaService,
            @Value("${gamerest.partidas-en-curso.ttl:PT6H}") Duration ttl,
            Clock reloj
    ) {
        this.redis = redis;
        this.videojuegoRepository = videojuegoRepository;
        this.jugadorRepository = jugadorRepository;
        this.partidaService = partidaService;
        this.ttl = ttl;
        this.reloj = reloj;
    }

    static String clave(String id) {
        return "partida_en_curso:" + id;
    }

    static String claveJugador(String jugadorId) {
        return "jugador:" + jugadorId + ":partida_en_curso";
    }

    // Iniciar una partida
    public PartidaEnCursoResponse iniciar(PartidaEnCursoRequest request) {
        Videojuego videojuego = videojuegoRepository.findById(request.videojuegoId())
                .orElseThrow(() -> new IllegalArgumentException("El videojuego no existe"));
        if (videojuego.getModos() != null && !videojuego.getModos().isEmpty()
                && videojuego.getModos().stream().noneMatch(m -> m.equalsIgnoreCase(request.modo()))) {
            throw new IllegalArgumentException("El modo no está permitido para este videojuego");
        }

        Set<String> vistos = new HashSet<>();
        for (PartidaEnCursoRequest.Participante p : request.participantes()) {
            if (!vistos.add(p.jugadorId())) {
                throw new IllegalArgumentException(
                        "El jugador aparece más de una vez en la partida: " + p.jugadorId());
            }
            if (!jugadorRepository.existsById(p.jugadorId())) {
                throw new IllegalArgumentException("No existe el jugador con ID: " + p.jugadorId());
            }
        }

        Guardada partida = new Guardada(
                UUID.randomUUID().toString(),
                request.videojuegoId(),
                request.temporadaId(),
                request.torneoId(),
                request.modo(),
                request.mapa(),
                reloj.millis(),
                List.copyOf(request.participantes()),
                new LinkedHashMap<>()
        );

        try {
            ocuparJugadores(partida);
            redis.opsForValue().set(clave(partida.id()), json(partida), ttl);
            redis.opsForSet().add(INDICE, partida.id());
        } catch (DataAccessException e) {
            throw noDisponible();
        }
        return respuesta(partida);
    }

    // Reservar a cada jugador; si alguno ya está jugando, se deshace todo
    private void ocuparJugadores(Guardada partida) {
        List<String> ocupados = new ArrayList<>();
        for (PartidaEnCursoRequest.Participante p : partida.participantes()) {
            Boolean libre = redis.opsForValue().setIfAbsent(claveJugador(p.jugadorId()), partida.id(), ttl);
            if (!Boolean.TRUE.equals(libre)) {
                ocupados.forEach(j -> redis.delete(claveJugador(j)));
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "El jugador " + p.jugadorId() + " ya está en otra partida en curso");
            }
            ocupados.add(p.jugadorId());
        }
    }

    // Consultar una partida en curso
    public PartidaEnCursoResponse consultar(String id) {
        return respuesta(leer(id));
    }

    // Listar las partidas en curso, opcionalmente de un videojuego
    public List<PartidaEnCursoResponse> listar(String videojuegoId) {
        try {
            Set<String> ids = redis.opsForSet().members(INDICE);
            if (ids == null || ids.isEmpty()) {
                return List.of();
            }
            List<String> idsOrdenados = new ArrayList<>(ids);
            List<String> valores = redis.opsForValue().multiGet(idsOrdenados.stream().map(PartidaEnCursoService::clave).toList());
            List<PartidaEnCursoResponse> respuesta = new ArrayList<>();
            for (int i = 0; i < idsOrdenados.size(); i++) {
                String valor = valores == null ? null : valores.get(i);
                if (valor == null) {
                    // Expiró por TTL: se limpia del índice
                    redis.opsForSet().remove(INDICE, idsOrdenados.get(i));
                    continue;
                }
                Guardada partida = leerJson(valor);
                if (videojuegoId == null || videojuegoId.equals(partida.videojuegoId())) {
                    respuesta.add(respuesta(partida));
                }
            }
            respuesta.sort((a, b) -> a.inicio().compareTo(b.inicio()));
            return respuesta;
        } catch (DataAccessException e) {
            throw noDisponible();
        }
    }

    // Actualizar el marcador parcial
    public PartidaEnCursoResponse actualizarMarcador(String id, MarcadorRequest request) {
        Guardada actual = leer(id);
        Map<String, Object> marcador = new LinkedHashMap<>(actual.marcador());
        marcador.putAll(request.marcador());
        Guardada nueva = new Guardada(actual.id(), actual.videojuegoId(), actual.temporadaId(),
                actual.torneoId(), actual.modo(), actual.mapa(), actual.inicioEpochMs(),
                actual.participantes(), marcador);
        try {
            // Mientras haya actividad, la partida no expira
            redis.opsForValue().set(clave(id), json(nueva), ttl);
            for (PartidaEnCursoRequest.Participante p : nueva.participantes()) {
                redis.expire(claveJugador(p.jugadorId()), ttl);
            }
        } catch (DataAccessException e) {
            throw noDisponible();
        }
        return respuesta(nueva);
    }

    // Finalizar: se registra en MongoDB (RF-13) y sale de Redis
    public PartidaResponse finalizar(String id, FinalizarPartidaEnCursoRequest request) {
        Guardada partida = leer(id);

        Map<String, FinalizarPartidaEnCursoRequest.Resultado> resultados = new HashMap<>();
        for (FinalizarPartidaEnCursoRequest.Resultado r : request.participantes()) {
            resultados.put(r.jugadorId(), r);
        }
        Set<String> enPartida = partida.participantes().stream()
                .map(PartidaEnCursoRequest.Participante::jugadorId)
                .collect(Collectors.toSet());
        if (!resultados.keySet().equals(enPartida)) {
            throw new IllegalArgumentException(
                    "Se debe enviar el resultado de exactamente los jugadores de la partida");
        }

        List<PartidaRequest.ParticipanteRequest> participantes = partida.participantes().stream()
                .map(p -> {
                    FinalizarPartidaEnCursoRequest.Resultado r = resultados.get(p.jugadorId());
                    return new PartidaRequest.ParticipanteRequest(
                            p.jugadorId(), p.equipoId(), p.personaje(), r.resultadoIndividual(), r.metricas());
                })
                .toList();

        LocalDateTime inicio = LocalDateTime.ofInstant(Instant.ofEpochMilli(partida.inicioEpochMs()), reloj.getZone());
        int duracion = request.duracionMinutos() != null
                ? request.duracionMinutos()
                : (int) Math.max(1, Math.ceil(transcurridoSegundos(partida) / 60.0));

        // Si alguna validación falla, la partida sigue en curso para corregir y reintentar
        PartidaResponse guardada = partidaService.crearPartida(new PartidaRequest(
                partida.videojuegoId(),
                partida.temporadaId(),
                partida.torneoId(),
                inicio,
                duracion,
                partida.modo(),
                Objects.requireNonNullElse(request.mapa(), partida.mapa()),
                request.resultado(),
                Partida.EstadoPartida.FINALIZADA,
                participantes
        ));

        borrar(partida);
        return guardada;
    }

    // Cancelar: la partida se descarta sin registrarse
    public void cancelar(String id) {
        borrar(leer(id));
    }

    private void borrar(Guardada partida) {
        try {
            redis.delete(clave(partida.id()));
            redis.opsForSet().remove(INDICE, partida.id());
            for (PartidaEnCursoRequest.Participante p : partida.participantes()) {
                redis.delete(claveJugador(p.jugadorId()));
            }
        } catch (DataAccessException e) {
            throw noDisponible();
        }
    }

    private Guardada leer(String id) {
        String valor;
        try {
            valor = redis.opsForValue().get(clave(id));
        } catch (DataAccessException e) {
            throw noDisponible();
        }
        if (valor == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "No hay una partida en curso con ID: " + id);
        }
        return leerJson(valor);
    }

    private long transcurridoSegundos(Guardada partida) {
        return Math.max(0, (reloj.millis() - partida.inicioEpochMs()) / 1000);
    }

    private PartidaEnCursoResponse respuesta(Guardada p) {
        return new PartidaEnCursoResponse(
                p.id(), p.videojuegoId(), p.temporadaId(), p.torneoId(), p.modo(), p.mapa(),
                LocalDateTime.ofInstant(Instant.ofEpochMilli(p.inicioEpochMs()), reloj.getZone()),
                transcurridoSegundos(p), p.participantes(), p.marcador());
    }

    private String json(Guardada partida) {
        return convertir(m -> m.writeValueAsString(partida));
    }

    private Guardada leerJson(String valor) {
        return convertir(m -> m.readValue(valor, Guardada.class));
    }

    private interface Conversion<T> {
        T aplicar(ObjectMapper mapper) throws JsonProcessingException;
    }

    private <T> T convertir(Conversion<T> conversion) {
        try {
            return conversion.aplicar(mapper);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("No se pudo convertir la partida en curso", e);
        }
    }

    private ResponseStatusException noDisponible() {
        return new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE, "El servicio de partidas en curso no está disponible");
    }
}
