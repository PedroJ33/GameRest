package com.example.gamerest.repository;

import com.example.gamerest.entity.Videojuego;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface VideojuegoRepository
        extends MongoRepository<Videojuego, String> {

    Optional<Videojuego> findByTituloIgnoreCase(String titulo);

    boolean existsByTituloIgnoreCase(String titulo);

    boolean existsBySteamAppId(Integer steamAppId);

    List<Videojuego> findByGeneroIgnoreCase(String genero);

    List<Videojuego> findByPlataformasContainingIgnoreCase(String plataforma);

    List<Videojuego> findByDesarrolladoraIgnoreCase(String desarrolladora);

    List<Videojuego> findByActivoTrue();

    List<Videojuego> findByGeneroIgnoreCaseAndActivoTrue(String genero);

    List<Videojuego> findByPlataformasContainingIgnoreCaseAndActivoTrue(
            String plataforma
    );

    List<Videojuego> findByDesarrolladoraIgnoreCaseAndActivoTrue(
            String desarrolladora
    );

}
