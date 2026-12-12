
package com.example.gamerest.service;

import com.example.gamerest.entity.EstadisticaTemporada;
import com.example.gamerest.entity.Temporada;
import com.example.gamerest.repository.EstadisticaTemporadaRepository;
import com.example.gamerest.repository.TemporadaRepository;
import com.example.gamerest.dto.EstadisticaTemporadaResponse;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.NOT_FOUND;

import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class EstadisticaTemporadaService {

    private final EstadisticaTemporadaRepository estadisticaRepository;
    private final TemporadaRepository temporadaRepository;

    public EstadisticaTemporadaService(
            EstadisticaTemporadaRepository estadisticaRepository,
            TemporadaRepository temporadaRepository
    ) {
        this.estadisticaRepository = estadisticaRepository;
        this.temporadaRepository = temporadaRepository;
    }

    // Registrar el resultado de una partida en las estadísticas de temporada
    public EstadisticaTemporada registrarResultadoPartida(
            String temporadaId,
            String jugadorId,
            String videojuegoId,
            boolean victoria,
            Double puntajeHabilidad,
            Map<String, Double> metricas
    ) {

        Temporada temporada = temporadaRepository.findById(temporadaId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND,
                        "No se encontró la temporada"
                ));

        if (temporada.getEstado() != Temporada.EstadoTemporada.ACTIVA) {
            throw new IllegalArgumentException(
                    "No se pueden registrar estadísticas en una temporada finalizada"
            );
        }

        EstadisticaTemporada estadistica =
                estadisticaRepository
                        .findByTemporadaIdAndJugadorIdAndVideojuegoId(
                                temporadaId, jugadorId, videojuegoId
                        )
                        .orElseGet(() -> {
                            EstadisticaTemporada nueva =
                                    new EstadisticaTemporada();

                            nueva.setTemporadaId(temporadaId);
                            nueva.setJugadorId(jugadorId);
                            nueva.setVideojuegoId(videojuegoId);

                            return nueva;
                        });

        int partidasAnteriores = estadistica.getPartidasJugadas();

        estadistica.setPartidasJugadas(partidasAnteriores + 1);

        if (victoria) {
            estadistica.setVictorias(estadistica.getVictorias() + 1);
        } else {
            estadistica.setDerrotas(estadistica.getDerrotas() + 1);
        }

        double porcentaje = estadistica.getPartidasJugadas() > 0
                ? (estadistica.getVictorias() * 100.0)
                / estadistica.getPartidasJugadas()
                : 0.0;

        estadistica.setPorcentajeVictorias(porcentaje);

        if (puntajeHabilidad != null) {
            estadistica.setPuntajeHabilidad(puntajeHabilidad);
        }

        // Actualizar promedios de las métricas recibidas

// Actualizar promedios de las métricas recibidas
        if (metricas != null) {

            Map<String, Double> promedios =
                    estadistica.getMetricasPromedio();

            if (promedios == null) {
                promedios = new HashMap<>();
            }

            for (Map.Entry<String, Double> entrada : metricas.entrySet()) {

                String nombre = entrada.getKey();
                Double valor = entrada.getValue();

                if (nombre != null && valor != null) {

                    double promedioAnterior =
                            promedios.getOrDefault(nombre, 0.0);

                    double nuevoPromedio =
                            partidasAnteriores == 0
                                    ? valor
                                    : (promedioAnterior * partidasAnteriores
                                    + valor) / (partidasAnteriores + 1);

                    promedios.put(nombre, nuevoPromedio);
                }
            }

            estadistica.setMetricasPromedio(promedios);
        }

        return estadisticaRepository.save(estadistica);
    }

    // Consultar estadísticas de una temporada
    public List<EstadisticaTemporadaResponse> listarPorTemporada(
            String temporadaId
    ) {
        return estadisticaRepository.findByTemporadaId(temporadaId)
                .stream()
                .map(this::convertirResponse)
                .toList();
    }

    // Consultar estadísticas de un jugador
    public List<EstadisticaTemporadaResponse> listarPorJugador(
            String jugadorId
    ) {
        return estadisticaRepository.findByJugadorId(jugadorId)
                .stream()
                .map(this::convertirResponse)
                .toList();
    }

    // Convertir entidad a DTO
    private EstadisticaTemporadaResponse convertirResponse(
            EstadisticaTemporada estadistica
    ) {
        return new EstadisticaTemporadaResponse(
                estadistica.getId(),
                estadistica.getTemporadaId(),
                estadistica.getJugadorId(),
                estadistica.getVideojuegoId(),
                estadistica.getPartidasJugadas(),
                estadistica.getVictorias(),
                estadistica.getDerrotas(),
                estadistica.getPorcentajeVictorias(),
                estadistica.getPuntajeHabilidad(),
                estadistica.getMetricasPromedio()
        );
    }
}
