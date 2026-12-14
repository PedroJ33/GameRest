package com.example.gamerest.dto;

import java.util.List;

// Reseñas de un videojuego con su calificación promedio (RF-35).
// El promedio es null si aún no tiene reseñas.
public record ResenasVideojuegoResponse(
        Double promedio,
        long total,
        List<ResenaResponse> resenas
) {
}
