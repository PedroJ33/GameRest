package com.example.gamerest.dto;

import jakarta.validation.constraints.NotBlank;

// Cola de emparejamiento de un videojuego y modo (J-05)
public record ColaRequest(
        @NotBlank String videojuegoId,
        @NotBlank String modo
) {
}
