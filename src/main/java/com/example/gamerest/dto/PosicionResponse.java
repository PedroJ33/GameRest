package com.example.gamerest.dto;

// Una fila de la tabla de posiciones de un torneo (RF-48)
public record PosicionResponse(
        int posicion,
        String participanteId,
        int jugados,
        int ganados,
        int perdidos,
        int puntos
) {
}
