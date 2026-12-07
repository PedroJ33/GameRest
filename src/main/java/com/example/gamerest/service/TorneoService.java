package com.example.gamerest.service;

import com.example.gamerest.dto.TorneoRequest;
import com.example.gamerest.dto.TorneoResponse;
import com.example.gamerest.entity.Torneo;
import com.example.gamerest.entity.Videojuego;
import com.example.gamerest.repository.TorneoRepository;
import com.example.gamerest.repository.VideojuegoRepository;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@Service
public class TorneoService {

    private static final int MIN_INSCRITOS = 16;

    private final TorneoRepository torneoRepository;
    private final VideojuegoRepository videojuegoRepository;
    private final MongoTemplate mongoTemplate;

    public TorneoService(
            TorneoRepository torneoRepository,
            VideojuegoRepository videojuegoRepository,
            MongoTemplate mongoTemplate
    ) {
        this.torneoRepository = torneoRepository;
        this.videojuegoRepository = videojuegoRepository;
        this.mongoTemplate = mongoTemplate;
    }

    // ---------- CRUD ----------

    // Crear torneo (siempre inicia en INSCRIPCIONES)
    public TorneoResponse crear(TorneoRequest request) {

        validar(request);

        Torneo torneo = new Torneo();
        torneo.setNombre(request.getNombre());
        torneo.setVideojuegoId(request.getVideojuegoId());
        torneo.setTemporadaId(request.getTemporadaId());
        torneo.setFechaInicio(request.getFechaInicio());
        torneo.setFechaFin(request.getFechaFin());
        torneo.setFormato(request.getFormato());
        torneo.setTipo(request.getTipo());
        torneo.setEstado(Torneo.Estado.INSCRIPCIONES);
        torneo.setInscritos(new ArrayList<>());

        return convertirRespuesta(torneoRepository.save(torneo));
    }

    // Listar torneos con filtros opcionales
    public List<TorneoResponse> listar(
            Torneo.Estado estado,
            String videojuegoId
    ) {
        List<Torneo> torneos;

        if (estado != null && videojuegoId != null) {
            torneos = torneoRepository
                    .findByEstadoAndVideojuegoId(estado, videojuegoId);
        } else if (estado != null) {
            torneos = torneoRepository.findByEstado(estado);
        } else if (videojuegoId != null) {
            torneos = torneoRepository.findByVideojuegoId(videojuegoId);
        } else {
            torneos = torneoRepository.findAll();
        }

        return torneos.stream().map(this::convertirRespuesta).toList();
    }

    public TorneoResponse buscarPorId(String id) {
        return convertirRespuesta(obtenerTorneo(id));
    }

    // Actualizar datos editables; solo mientras está en INSCRIPCIONES
    public TorneoResponse actualizar(String id, TorneoRequest request) {

        Torneo torneo = obtenerTorneo(id);

        validar(request);

        if (!torneo.getVideojuegoId().equals(request.getVideojuegoId())
                || torneo.getTipo() != request.getTipo()) {
            throw new ResponseStatusException(
                    CONFLICT,
                    "El videojuego y el tipo de torneo no se pueden modificar"
            );
        }

        // Se actualizan solo los campos editables y se exige el estado en la
        // misma operación, para no pisar inscripciones concurrentes.
        Update cambios = new Update()
                .set("nombre", request.getNombre())
                .set("temporadaId", request.getTemporadaId())
                .set("fechaInicio", request.getFechaInicio())
                .set("fechaFin", request.getFechaFin())
                .set("formato", request.getFormato());

        if (mongoTemplate.updateFirst(
                enInscripciones(id), cambios, Torneo.class
        ).getMatchedCount() == 0) {
            throw new ResponseStatusException(
                    CONFLICT,
                    "Solo se puede modificar un torneo en inscripciones"
            );
        }

        return convertirRespuesta(obtenerTorneo(id));
    }

    // Eliminar; solo mientras está en INSCRIPCIONES
    public void eliminar(String id) {

        obtenerTorneo(id);

        if (mongoTemplate.remove(
                enInscripciones(id), Torneo.class
        ).getDeletedCount() == 0) {
            throw new ResponseStatusException(
                    CONFLICT,
                    "Solo se puede eliminar un torneo en inscripciones"
            );
        }
    }

    // ---------- Inscripciones ----------

    public TorneoResponse inscribir(String id, String participanteId) {

        Torneo torneo = obtenerTorneo(id);

        if (torneo.getInscritos().contains(participanteId)) {
            throw new ResponseStatusException(
                    CONFLICT, "El participante ya está inscrito"
            );
        }

        // $addToSet con el filtro de estado y de no-inscrito en la misma
        // operación: evita duplicados e inscripciones tardías por concurrencia.
        Query query = enInscripciones(id)
                .addCriteria(Criteria.where("inscritos").ne(participanteId));

        if (mongoTemplate.updateFirst(
                query,
                new Update().addToSet("inscritos", participanteId),
                Torneo.class
        ).getMatchedCount() == 0) {
            throw new ResponseStatusException(
                    CONFLICT,
                    "No se aceptan inscripciones: el torneo ya inició "
                            + "o el participante ya está inscrito"
            );
        }

        return convertirRespuesta(obtenerTorneo(id));
    }

    public TorneoResponse retirarInscripcion(String id, String participanteId) {

        Torneo torneo = obtenerTorneo(id);

        if (!torneo.getInscritos().contains(participanteId)) {
            throw new ResponseStatusException(
                    NOT_FOUND, "El participante no está inscrito"
            );
        }

        if (mongoTemplate.updateFirst(
                enInscripciones(id),
                new Update().pull("inscritos", participanteId),
                Torneo.class
        ).getMatchedCount() == 0) {
            throw new ResponseStatusException(
                    CONFLICT,
                    "No se puede retirar la inscripción: el torneo ya inició"
            );
        }

        return convertirRespuesta(obtenerTorneo(id));
    }

    // ---------- Ciclo de vida ----------

    // INSCRIPCIONES -> EN_CURSO (requiere un mínimo de inscritos)
    public TorneoResponse iniciar(String id) {

        Torneo torneo = obtenerTorneo(id);

        if (torneo.getEstado() != Torneo.Estado.INSCRIPCIONES) {
            throw new ResponseStatusException(
                    CONFLICT, "Solo se puede iniciar un torneo en inscripciones"
            );
        }

        if (torneo.getInscritos().size() < MIN_INSCRITOS) {
            throw new ResponseStatusException(
                    CONFLICT,
                    "Se necesitan al menos " + MIN_INSCRITOS
                            + " inscritos para iniciar el torneo"
            );
        }

        // El filtro repite el estado y el mínimo de inscritos para que un
        // retiro o un inicio simultáneo no deje el torneo en un estado inválido.
        Query query = conEstado(id, Torneo.Estado.INSCRIPCIONES)
                .addCriteria(Criteria
                        .where("inscritos." + (MIN_INSCRITOS - 1))
                        .exists(true));

        if (mongoTemplate.updateFirst(
                query,
                new Update().set("estado", Torneo.Estado.EN_CURSO),
                Torneo.class
        ).getMatchedCount() == 0) {
            throw new ResponseStatusException(
                    CONFLICT, "No se pudo iniciar el torneo, intenta de nuevo"
            );
        }

        return convertirRespuesta(obtenerTorneo(id));
    }

    // EN_CURSO -> FINALIZADO (registra al ganador, que debe estar inscrito)
    public TorneoResponse finalizar(String id, String ganadorId) {

        Torneo torneo = obtenerTorneo(id);

        if (torneo.getEstado() != Torneo.Estado.EN_CURSO) {
            throw new ResponseStatusException(
                    CONFLICT, "Solo se puede finalizar un torneo en curso"
            );
        }

        if (!torneo.getInscritos().contains(ganadorId)) {
            throw new ResponseStatusException(
                    BAD_REQUEST, "El ganador debe ser un participante inscrito"
            );
        }

        if (mongoTemplate.updateFirst(
                conEstado(id, Torneo.Estado.EN_CURSO),
                new Update()
                        .set("estado", Torneo.Estado.FINALIZADO)
                        .set("ganadorId", ganadorId),
                Torneo.class
        ).getMatchedCount() == 0) {
            throw new ResponseStatusException(
                    CONFLICT, "El torneo ya no está en curso"
            );
        }

        // Pendiente (RF-24): actualizar torneos ganados del jugador o equipo
        // y evaluar logros cuando existan esas entidades.

        return convertirRespuesta(obtenerTorneo(id));
    }

    // INSCRIPCIONES o EN_CURSO -> CANCELADO (no se puede cancelar un
    // torneo finalizado ni uno ya cancelado)
    public TorneoResponse cancelar(String id) {

        Torneo torneo = obtenerTorneo(id);

        if (torneo.getEstado() == Torneo.Estado.FINALIZADO
                || torneo.getEstado() == Torneo.Estado.CANCELADO) {
            throw new ResponseStatusException(
                    CONFLICT,
                    "No se puede cancelar un torneo " + torneo.getEstado()
            );
        }

        Query query = new Query(
                Criteria.where("id").is(id)
                        .and("estado").in(
                                Torneo.Estado.INSCRIPCIONES,
                                Torneo.Estado.EN_CURSO
                        )
        );

        if (mongoTemplate.updateFirst(
                query,
                new Update().set("estado", Torneo.Estado.CANCELADO),
                Torneo.class
        ).getMatchedCount() == 0) {
            throw new ResponseStatusException(
                    CONFLICT, "El torneo ya no se puede cancelar"
            );
        }

        return convertirRespuesta(obtenerTorneo(id));
    }

    // ---------- Auxiliares ----------

    private Torneo obtenerTorneo(String id) {
        return torneoRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        NOT_FOUND, "No existe el torneo con ID: " + id
                ));
    }

    // Filtro: torneo con ese id que está en el estado indicado
    private Query conEstado(String id, Torneo.Estado estado) {
        return new Query(
                Criteria.where("id").is(id).and("estado").is(estado)
        );
    }

    // Filtro: torneo con ese id que sigue abierto a inscripciones
    private Query enInscripciones(String id) {
        return conEstado(id, Torneo.Estado.INSCRIPCIONES);
    }

    private void validar(TorneoRequest request) {

        if (request.getFechaFin().isBefore(request.getFechaInicio())) {
            throw new ResponseStatusException(
                    BAD_REQUEST,
                    "La fecha de fin no puede ser anterior a la de inicio"
            );
        }

        Videojuego videojuego = videojuegoRepository
                .findById(request.getVideojuegoId())
                .orElseThrow(() -> new ResponseStatusException(
                        BAD_REQUEST, "El videojuego no existe"
                ));

        if (!Boolean.TRUE.equals(videojuego.getActivo())) {
            throw new ResponseStatusException(
                    BAD_REQUEST, "El videojuego está desactivado"
            );
        }

        // Pendiente (RF-20): validar que la temporada exista y que las
        // fechas del torneo estén dentro de su rango, cuando exista Temporada.
    }

    private TorneoResponse convertirRespuesta(Torneo torneo) {
        return new TorneoResponse(
                torneo.getId(),
                torneo.getNombre(),
                torneo.getVideojuegoId(),
                torneo.getTemporadaId(),
                torneo.getEstado(),
                torneo.getFechaInicio(),
                torneo.getFechaFin(),
                torneo.getFormato(),
                torneo.getTipo(),
                torneo.getInscritos(),
                torneo.getGanadorId()
        );
    }
}
