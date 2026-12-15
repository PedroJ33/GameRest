
package com.example.gamerest.service;

import com.example.gamerest.entity.EstadisticaTemporada;
import com.example.gamerest.entity.Temporada;
import com.example.gamerest.entity.Jugador;
import com.example.gamerest.entity.Partida;
import com.example.gamerest.repository.EstadisticaTemporadaRepository;
import com.example.gamerest.repository.JugadorRepository;
import com.example.gamerest.repository.PartidaRepository;
import com.example.gamerest.repository.TemporadaRepository;
import com.example.gamerest.dto.EstadisticaTemporadaResponse;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.NOT_FOUND;

import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class EstadisticaTemporadaService {

    private final EstadisticaTemporadaRepository estadisticaRepository;
    private final TemporadaRepository temporadaRepository;
    private final PartidaRepository partidaRepository;
    private final JugadorRepository jugadorRepository;

    public EstadisticaTemporadaService(
            EstadisticaTemporadaRepository estadisticaRepository,
            TemporadaRepository temporadaRepository,
            PartidaRepository partidaRepository,
            JugadorRepository jugadorRepository
    ) {
        this.estadisticaRepository = estadisticaRepository;
        this.temporadaRepository = temporadaRepository;
        this.partidaRepository = partidaRepository;
        this.jugadorRepository = jugadorRepository;
    }

    // RF-27: suma una partida finalizada a las estadísticas de la temporada
    // (por jugador y videojuego). El empate cuenta como partida jugada, pero
    // no como victoria ni derrota. Solo las métricas numéricas entran al promedio.
    public EstadisticaTemporada registrarResultadoPartida(
            String temporadaId,
            String jugadorId,
            String videojuegoId,
            String resultadoIndividual,
            Double puntajeHabilidad,
            Map<String, Object> metricas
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

        return acumular(temporadaId, jugadorId, videojuegoId,
                resultadoIndividual, puntajeHabilidad, metricas);
    }

    // Rellena las estadísticas que faltan a partir de las partidas
    // finalizadas (cargas anteriores a RF-27). No toca los registros que ya
    // existen, así que es seguro repetirlo. Devuelve cuántos registros creó.
    public int rellenarFaltantes() {

        Set<String> existentes = new HashSet<>();
        for (EstadisticaTemporada e : estadisticaRepository.findAll()) {
            existentes.add(clave(e.getTemporadaId(), e.getJugadorId(), e.getVideojuegoId()));
        }

        Map<String, Double> puntajes = new HashMap<>();
        for (Jugador j : jugadorRepository.findAll()) {
            if (j.getEstadisticas() != null) {
                puntajes.put(j.getId(), j.getEstadisticas().getPuntajeHabilidad());
            }
        }

        List<Partida> partidas = partidaRepository
                .findByEstado(Partida.EstadoPartida.FINALIZADA).stream()
                .filter(p -> p.getTemporadaId() != null)
                .sorted(Comparator.comparing(Partida::getFecha))
                .toList();

        Set<String> creados = new HashSet<>();
        for (Partida partida : partidas) {
            for (Partida.Participante p : partida.getParticipantes()) {
                String clave = clave(partida.getTemporadaId(), p.getJugadorId(), partida.getVideojuegoId());
                if (existentes.contains(clave)) {
                    continue;
                }
                acumular(partida.getTemporadaId(), p.getJugadorId(), partida.getVideojuegoId(),
                        p.getResultadoIndividual(), puntajes.get(p.getJugadorId()), p.getMetricas());
                creados.add(clave);
            }
        }
        return creados.size();
    }

    private static String clave(String temporadaId, String jugadorId, String videojuegoId) {
        return temporadaId + "|" + jugadorId + "|" + videojuegoId;
    }

    private EstadisticaTemporada acumular(
            String temporadaId,
            String jugadorId,
            String videojuegoId,
            String resultadoIndividual,
            Double puntajeHabilidad,
            Map<String, Object> metricas
    ) {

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

        if ("VICTORIA".equalsIgnoreCase(resultadoIndividual)) {
            estadistica.setVictorias(estadistica.getVictorias() + 1);
        } else if ("DERROTA".equalsIgnoreCase(resultadoIndividual)) {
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

            for (Map.Entry<String, Object> entrada : metricas.entrySet()) {

                String nombre = entrada.getKey();

                if (nombre != null && entrada.getValue() instanceof Number numero) {

                    double valor = numero.doubleValue();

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
