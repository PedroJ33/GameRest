
package com.example.gamerest.repository;

import com.example.gamerest.entity.Temporada;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.time.LocalDate;
import java.util.List;

public interface TemporadaRepository extends MongoRepository<Temporada, String> {

    List<Temporada> findByEstado(Temporada.EstadoTemporada estado);

    boolean existsByNombreIgnoreCase(String nombre);

    List<Temporada> findByFechaInicioLessThanEqualAndFechaFinGreaterThanEqual(
            LocalDate fechaFin,
            LocalDate fechaInicio
    );
}
