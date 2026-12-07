package com.example.gamerest.repository;

import com.example.gamerest.entity.Jugador;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface JugadorRepository extends MongoRepository<Jugador, String> {

    // Búsquedas por alias y correo
    Optional<Jugador> findByAliasIgnoreCase(String alias);

    Optional<Jugador> findByCorreoIgnoreCase(String correo);

    // Validar duplicados
    boolean existsByAliasIgnoreCase(String alias);

    boolean existsByCorreoIgnoreCase(String correo);

    // Búsquedas y filtros
    List<Jugador> findByAliasContainingIgnoreCase(String alias);

    List<Jugador> findByPaisIgnoreCase(String pais);

    List<Jugador> findByPlataformasContainingIgnoreCase(String plataforma);

    List<Jugador> findByGenerosFavoritosContainingIgnoreCase(String genero);

    List<Jugador> findByEstadisticas_Nivel(Integer nivel);
}