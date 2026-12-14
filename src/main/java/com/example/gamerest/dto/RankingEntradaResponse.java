package com.example.gamerest.dto;

// Una fila de un ranking en vivo (J-02)
public record RankingEntradaResponse(
        long posicion,
        String jugadorId,
        String alias,
        long puntos
) {
}
