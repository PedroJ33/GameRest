
package com.example.gamerest.repository;

import com.example.gamerest.entity.Equipo;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface EquipoRepository extends MongoRepository<Equipo, String> {

    Optional<Equipo> findByNombreIgnoreCase(String nombre);

    Optional<Equipo> findByTagIgnoreCase(String tag);

    boolean existsByNombreIgnoreCase(String nombre);

    boolean existsByTagIgnoreCase(String tag);

    List<Equipo> findByPaisIgnoreCase(String pais);

    List<Equipo> findByMiembrosJugadorId(String jugadorId);

    List<Equipo> findByCapitanId(String capitanId);
}
