package com.example.gamerest.dto;

// Sesión activa del jugador (J-04)
public record SesionResponse(
        String sesionId,
        String jugadorId,
        long expiraEnSegundos
) {
}
