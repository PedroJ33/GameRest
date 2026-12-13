package com.example.gamerest.service;

import com.example.gamerest.dto.LogroRequest;
import com.example.gamerest.dto.LogroResponse;
import com.example.gamerest.entity.Jugador;
import com.example.gamerest.entity.Logro;
import com.example.gamerest.repository.JugadorRepository;
import com.example.gamerest.repository.LogroRepository;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.query.Collation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@Service
public class LogroService {

    private static final Logger log = LoggerFactory.getLogger(LogroService.class);

    private final LogroRepository logroRepository;
    private final JugadorRepository jugadorRepository;
    private final MongoTemplate mongoTemplate;

    public LogroService(
            LogroRepository logroRepository,
            JugadorRepository jugadorRepository,
            MongoTemplate mongoTemplate
    ) {
        this.logroRepository = logroRepository;
        this.jugadorRepository = jugadorRepository;
        this.mongoTemplate = mongoTemplate;
    }

    // El nombre es único sin distinguir mayúsculas. Lo garantiza un índice
    // porque la creación automática de índices del proyecto está apagada;
    // así dos altas simultáneas con el mismo nombre no pasan las dos.
    @PostConstruct
    void crearIndiceNombre() {
        try {
            mongoTemplate.indexOps(Logro.class).createIndex(
                    new Index("nombre", Sort.Direction.ASC)
                            .named("nombre_unico")
                            .unique()
                            .collation(Collation.of("es").strength(
                                    Collation.ComparisonLevel.secondary()
                            ))
            );
        } catch (DataAccessException e) {
            log.error("No se pudo crear el índice único de logros.nombre: {}",
                    e.toString());
        }
    }

    // ---------- CRUD (RF-29) ----------

    public LogroResponse crear(LogroRequest request) {
        Logro logro = new Logro();
        aplicar(logro, request);
        return convertirRespuesta(guardar(logro));
    }

    public List<LogroResponse> listar() {
        return logroRepository.findAll().stream()
                .map(this::convertirRespuesta)
                .toList();
    }

    public LogroResponse buscarPorId(String id) {
        return convertirRespuesta(obtenerLogro(id));
    }

    // Cambiar la condición no retira el logro a quien ya lo obtuvo
    public LogroResponse actualizar(String id, LogroRequest request) {
        Logro logro = obtenerLogro(id);
        aplicar(logro, request);
        return convertirRespuesta(guardar(logro));
    }

    // Se borra del catálogo y de los jugadores que lo tenían, para no
    // dejar referencias a un logro inexistente. Primero el catálogo: si
    // falla lo segundo, quedan referencias huérfanas pero no se pierde
    // ningún logro que siga existiendo.
    public void eliminar(String id) {
        obtenerLogro(id);
        logroRepository.deleteById(id);

        mongoTemplate.updateMulti(
                Query.query(Criteria.where("logros.logroId").is(id)),
                new Update().pull(
                        "logros",
                        Query.query(Criteria.where("logroId").is(id))
                ),
                Jugador.class
        );
    }

    // ---------- Otorgamiento automático (RF-30) ----------

    // Se llama cada vez que cambian las estadísticas del jugador (partida
    // finalizada o torneo ganado). Otorga los logros del catálogo que aún
    // no tiene y cuya condición ya cumple. El filtro "logros.logroId $ne"
    // va dentro de la propia escritura: si dos evaluaciones simultáneas
    // otorgan el mismo logro, solo una lo agrega.
    public void evaluarLogros(String jugadorId) {
        Jugador jugador = jugadorRepository.findById(jugadorId).orElse(null);
        if (jugador == null) {
            return;
        }

        Set<String> obtenidos = jugador.getLogros().stream()
                .map(Jugador.LogroJugador::getLogroId)
                .collect(Collectors.toSet());

        for (Logro logro : logroRepository.findAll()) {
            if (obtenidos.contains(logro.getId())
                    || !cumple(jugador.getEstadisticas(), logro.getCondicion())) {
                continue;
            }
            mongoTemplate.updateFirst(
                    Query.query(Criteria.where("_id").is(jugadorId)
                            .and("logros.logroId").ne(logro.getId())),
                    new Update().push("logros", new Jugador.LogroJugador(
                            logro.getId(), LocalDateTime.now()
                    )),
                    Jugador.class
            );
        }
    }

    private boolean cumple(Jugador.Estadisticas e, Logro.Condicion c) {
        if (e == null || c == null || c.getTipo() == null
                || c.getValorObjetivo() == null) {
            return false;
        }
        Number actual = switch (c.getTipo()) {
            case PARTIDAS_JUGADAS -> e.getPartidasJugadas();
            case VICTORIAS -> e.getVictorias();
            case HORAS_JUGADAS -> e.getHorasJugadas();
            case NIVEL -> e.getNivel();
            case PUNTAJE_HABILIDAD -> e.getPuntajeHabilidad();
            case TORNEOS_GANADOS -> e.getTorneosGanados();
        };
        return actual != null && actual.doubleValue() >= c.getValorObjetivo();
    }

    // ---------- Auxiliares ----------

    private Logro obtenerLogro(String id) {
        return logroRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        NOT_FOUND, "Logro no encontrado"
                ));
    }

    private void aplicar(Logro logro, LogroRequest request) {
        logro.setNombre(request.getNombre().strip());
        logro.setDescripcion(request.getDescripcion().strip());
        logro.setCondicion(request.getCondicion());
        logro.setPuntos(request.getPuntos());
    }

    private Logro guardar(Logro logro) {
        try {
            return logroRepository.save(logro);
        } catch (DuplicateKeyException e) {
            throw new ResponseStatusException(
                    CONFLICT, "Ya existe un logro con ese nombre"
            );
        }
    }

    private LogroResponse convertirRespuesta(Logro logro) {
        return new LogroResponse(
                logro.getId(),
                logro.getNombre(),
                logro.getDescripcion(),
                logro.getCondicion(),
                logro.getPuntos()
        );
    }
}
