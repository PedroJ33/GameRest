package com.example.gamerest.repository;

import com.example.gamerest.entity.Torneo;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface TorneoRepository extends MongoRepository<Torneo, String> {

    List<Torneo> findByEstado(Torneo.Estado estado);

    List<Torneo> findByVideojuegoId(String videojuegoId);

    List<Torneo> findByEstadoAndVideojuegoId(
            Torneo.Estado estado,
            String videojuegoId
    );
}
