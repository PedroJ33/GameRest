package com.example.gamerest.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

// Iniciar una partida en curso (J-03)
public record PartidaEnCursoRequest(

        @NotBlank
        String videojuegoId,

        String temporadaId,

        String torneoId,

        @NotBlank
        String modo,

        String mapa,

        @NotNull(message = "Una partida debe tener al menos dos participantes")
        @Size(min = 2, message = "Una partida debe tener al menos dos participantes")
        List<@Valid Participante> participantes

) {

    public record Participante(
            @NotBlank String jugadorId,
            String equipoId,
            String personaje
    ) {
    }
}
