package com.example.gamerest.service;

import com.example.gamerest.dto.ResenaRequest;
import com.example.gamerest.dto.ResenaResponse;
import com.example.gamerest.dto.ResenasVideojuegoResponse;
import com.example.gamerest.entity.Resena;
import com.example.gamerest.entity.Videojuego;
import com.example.gamerest.repository.JugadorRepository;
import com.example.gamerest.repository.ResenaRepository;
import com.example.gamerest.repository.VideojuegoRepository;
import jakarta.annotation.PostConstruct;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.index.CompoundIndexDefinition;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.NOT_FOUND;

// Reseñas y calificaciones de videojuegos (RF-34, RF-35)
@Service
public class ResenaService {

    private static final Logger log = LoggerFactory.getLogger(ResenaService.class);

    private final ResenaRepository resenaRepository;
    private final VideojuegoRepository videojuegoRepository;
    private final JugadorRepository jugadorRepository;
    private final MongoTemplate mongoTemplate;

    public ResenaService(
            ResenaRepository resenaRepository,
            VideojuegoRepository videojuegoRepository,
            JugadorRepository jugadorRepository,
            MongoTemplate mongoTemplate
    ) {
        this.resenaRepository = resenaRepository;
        this.videojuegoRepository = videojuegoRepository;
        this.jugadorRepository = jugadorRepository;
        this.mongoTemplate = mongoTemplate;
    }

    // Una reseña por jugador y videojuego, garantizado por índice porque la
    // creación automática de índices del proyecto está apagada.
    @PostConstruct
    void crearIndiceUnico() {
        try {
            mongoTemplate.indexOps(Resena.class).createIndex(
                    new CompoundIndexDefinition(
                            new Document("jugador_id", 1).append("videojuego_id", 1))
                            .named("jugador_videojuego_unico")
                            .unique());
        } catch (DataAccessException e) {
            log.error("No se pudo crear el índice único de reseñas: {}", e.toString());
        }
    }

    public ResenaResponse crear(String videojuegoId, String jugadorId, ResenaRequest request) {
        Videojuego videojuego = obtenerVideojuego(videojuegoId);
        if (!Boolean.TRUE.equals(videojuego.getActivo())) {
            throw new IllegalArgumentException("El videojuego está desactivado");
        }
        if (!jugadorRepository.existsById(jugadorId)) {
            throw new ResponseStatusException(NOT_FOUND, "Jugador no encontrado");
        }

        Resena resena = new Resena(null, jugadorId, videojuegoId,
                request.getCalificacion(), request.getComentario().trim(),
                LocalDateTime.now());
        try {
            return convertir(resenaRepository.save(resena));
        } catch (DuplicateKeyException e) {
            throw new ResponseStatusException(CONFLICT,
                    "Ya publicaste una reseña de este videojuego");
        }
    }

    // Solo el autor edita; la fecha original se conserva
    public ResenaResponse actualizar(String id, String jugadorId, ResenaRequest request) {
        Resena resena = obtenerDelAutor(id, jugadorId);
        resena.setCalificacion(request.getCalificacion());
        resena.setComentario(request.getComentario().trim());
        return convertir(resenaRepository.save(resena));
    }

    public void eliminar(String id, String jugadorId) {
        resenaRepository.delete(obtenerDelAutor(id, jugadorId));
    }

    // orden: "fecha" (más recientes primero) o "calificacion" (mejores primero)
    public ResenasVideojuegoResponse listarPorVideojuego(String videojuegoId, String orden) {
        Sort sort = switch (orden == null ? "fecha" : orden.toLowerCase()) {
            case "fecha" -> Sort.by(Sort.Direction.DESC, "fecha");
            case "calificacion" -> Sort.by(Sort.Direction.DESC, "calificacion")
                    .and(Sort.by(Sort.Direction.DESC, "fecha"));
            default -> throw new IllegalArgumentException(
                    "Orden no válido. Use: fecha o calificacion");
        };
        obtenerVideojuego(videojuegoId);

        List<ResenaResponse> resenas = mongoTemplate.find(
                        Query.query(Criteria.where("videojuegoId").is(videojuegoId)).with(sort),
                        Resena.class)
                .stream().map(this::convertir).toList();
        return new ResenasVideojuegoResponse(
                promedio(videojuegoId), resenas.size(), resenas);
    }

    // Promedio calculado en la base de datos, redondeado a 2 decimales
    // (null si no hay reseñas)
    Double promedio(String videojuegoId) {
        Document resultado = mongoTemplate.aggregate(
                Aggregation.newAggregation(
                        Aggregation.match(Criteria.where("videojuego_id")
                                .is(new ObjectId(videojuegoId))),
                        Aggregation.group().avg("calificacion").as("promedio")),
                Resena.class, Document.class).getUniqueMappedResult();
        if (resultado == null) {
            return null;
        }
        return Math.round(resultado.getDouble("promedio") * 100.0) / 100.0;
    }

    private Resena obtenerDelAutor(String id, String jugadorId) {
        Resena resena = resenaRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        NOT_FOUND, "Reseña no encontrada"));
        if (!resena.getJugadorId().equals(jugadorId)) {
            throw new ResponseStatusException(FORBIDDEN,
                    "Solo el autor puede modificar su reseña");
        }
        return resena;
    }

    private Videojuego obtenerVideojuego(String id) {
        return videojuegoRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        NOT_FOUND, "Videojuego no encontrado"));
    }

    private ResenaResponse convertir(Resena r) {
        return new ResenaResponse(r.getId(), r.getJugadorId(), r.getVideojuegoId(),
                r.getCalificacion(), r.getComentario(), r.getFecha());
    }
}
