package com.example.gamerest.dto;

// Una fila de la tabla de posiciones de un torneo (RF-23, RF-48).
// diferencia = ganados - perdidos
public record PosicionResponse(
        int posicion,
        String participanteId,
        int jugados,
        int ganados,
        int empatados,
        int perdidos,
        int diferencia,
        int puntos
) {
}
