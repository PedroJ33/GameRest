package com.example.gamerest.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

// Respuestas de los reportes de /api/reportes (J-07 a J-15, RF-41 a RF-49).
// Los porcentajes van de 0 a 100 con dos decimales.
public final class ReporteResponse {

    private ReporteResponse() {
    }

    // RF-41: jugadores con más victorias
    public record TopVictorias(
            int posicion,
            String jugadorId,
            String alias,
            String pais,
            long partidas,
            long victorias,
            long empates,
            long derrotas,
            double porcentajeVictorias
    ) {
    }

    // RF-42: videojuegos más populares
    public record JuegoPopular(
            int posicion,
            String videojuegoId,
            String titulo,
            String genero,
            long partidas,
            long jugadoresUnicos,
            double horasJugadas
    ) {
    }

    // RF-43: rendimiento de jugadores o equipos en una temporada
    public record RendimientoTemporada(
            String temporadaId,
            String nombre,
            LocalDate fechaInicio,
            LocalDate fechaFin,
            String tipo,
            long participantes,
            long partidas,
            long victorias,
            double porcentajeVictorias,
            Map<String, Double> metricasPromedio
    ) {
    }

    // RF-44: mejores equipos
    public record MejorEquipo(
            int posicion,
            String equipoId,
            String nombre,
            String tag,
            long partidas,
            long victorias,
            long derrotas,
            long torneosGanados,
            double efectividad
    ) {
    }

    // RF-45: estadísticas por género
    public record EstadisticaGenero(
            String genero,
            long videojuegos,
            long partidas,
            long jugadoresUnicos,
            double duracionPromedioMinutos
    ) {
    }

    // RF-47: un punto de la evolución de un jugador
    public record EvolucionTemporada(
            String temporadaId,
            String nombre,
            LocalDate fechaInicio,
            long partidas,
            long victorias,
            long derrotas,
            long empates,
            double porcentajeVictorias,
            Double variacionPorcentaje,
            Double puntajeHabilidad,
            Map<String, Double> metricasPromedio
    ) {
    }

    public record Evolucion(
            String jugadorId,
            String alias,
            String videojuegoId,
            List<EvolucionTemporada> temporadas
    ) {
    }

    // RF-49: un grupo del clasificador de jugadores
    public record GrupoJugadores(
            String grupo,
            long jugadores,
            double promedioPartidas,
            double promedioVictorias,
            double porcentajeVictorias,
            double promedioHorasJugadas,
            double promedioNivel,
            double promedioPuntajeHabilidad
    ) {
    }

    // RF-46: una página de resultados
    public record Pagina<T>(
            List<T> contenido,
            int pagina,
            int tamano,
            long totalElementos,
            int totalPaginas
    ) {
    }
}
