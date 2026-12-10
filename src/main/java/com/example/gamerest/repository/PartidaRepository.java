
package com.example.gamerest.repository;

import com.example.gamerest.entity.Partida;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface PartidaRepository extends MongoRepository<Partida, String> {

    // Buscar partidas por videojuego
    List<Partida> findByVideojuegoId(String videojuegoId);

    // Buscar partidas por temporada
    List<Partida> findByTemporadaId(String temporadaId);

    // Buscar partidas por torneo
    List<Partida> findByTorneoId(String torneoId);

    // Buscar partidas por estado
    List<Partida> findByEstado(Partida.EstadoPartida estado);

    // Buscar partidas en las que participó un jugador
    List<Partida> findByParticipantesJugadorId(String jugadorId);

    // Buscar partidas de un jugador en un videojuego
    List<Partida> findByVideojuegoIdAndParticipantesJugadorId(
            String videojuegoId,
            String jugadorId
    );
    // Historial de partidas de un jugador, ordenado por fecha
    Page<Partida> findByParticipantesJugadorIdOrderByFechaDesc(
            String jugadorId,
            Pageable pageable
    );
    // Historial de un jugador filtrado por videojuego
    Page<Partida> findByParticipantesJugadorIdAndVideojuegoIdOrderByFechaDesc(
            String jugadorId,
            String videojuegoId,
            Pageable pageable
    );
    Page<Partida> findByParticipantesEquipoIdOrderByFechaDesc(
            String equipoId,
            Pageable pageable
    );
    Page<Partida> findByParticipantesEquipoIdAndVideojuegoIdOrderByFechaDesc(
            String equipoId,
            String videojuegoId,
            Pageable pageable
    );
    Page<Partida> findByVideojuegoIdOrderByFechaDesc(
            String videojuegoId,
            Pageable pageable
    );
}

