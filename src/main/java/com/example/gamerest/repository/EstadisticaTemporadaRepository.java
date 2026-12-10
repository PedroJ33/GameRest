
package com.example.gamerest.repository;

import com.example.gamerest.entity.EstadisticaTemporada;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface EstadisticaTemporadaRepository
        extends MongoRepository<EstadisticaTemporada, String> {

    List<EstadisticaTemporada> findByTemporadaId(String temporadaId);

    List<EstadisticaTemporada> findByJugadorId(String jugadorId);

    List<EstadisticaTemporada> findByVideojuegoId(String videojuegoId);

    Optional<EstadisticaTemporada> findByTemporadaIdAndJugadorIdAndVideojuegoId(
            String temporadaId,
            String jugadorId,
            String videojuegoId
    );
}
