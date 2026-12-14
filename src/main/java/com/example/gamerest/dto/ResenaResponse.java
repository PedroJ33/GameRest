package com.example.gamerest.dto;

import java.time.LocalDateTime;

public record ResenaResponse(
        String id,
        String jugadorId,
        String videojuegoId,
        Integer calificacion,
        String comentario,
        LocalDateTime fecha
) {
}
