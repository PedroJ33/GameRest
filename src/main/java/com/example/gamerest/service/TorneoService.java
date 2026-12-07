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

    // ---------- Auxiliares ----------

    private Torneo obtenerTorneo(String id) {
        return torneoRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        NOT_FOUND, "No existe el torneo con ID: " + id
                ));
    }

    // Filtro: torneo con ese id que sigue abierto a inscripciones
    private Query enInscripciones(String id) {
        return new Query(
                Criteria.where("id").is(id)
                        .and("estado").is(Torneo.Estado.INSCRIPCIONES)
        );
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
                torneo.getInscritos()
        );
    }
}
