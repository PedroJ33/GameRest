
package com.example.gamerest.dto;

import java.util.Map;

public record EstadisticaTemporadaResponse(

        String id,
        String temporadaId,
        String jugadorId,
        String videojuegoId,
        Integer partidasJugadas,
        Integer victorias,
        Integer derrotas,
        Double porcentajeVictorias,
        Double puntajeHabilidad,
        Map<String, Double> metricasPromedio

) {
}
