package com.example.gamerest.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Positive;

import java.util.List;
import java.util.Map;

// Cerrar una partida en curso y trasladarla a MongoDB (J-03, RF-37 -> RF-13).
// duracionMinutos es opcional: si no llega, se usa el tiempo transcurrido.
public record FinalizarPartidaEnCursoRequest(

        @NotBlank
        String resultado,

        String mapa,

        @Positive
        Integer duracionMinutos,

        @NotEmpty
        List<@Valid Resultado> participantes

) {

    public record Resultado(
            @NotBlank String jugadorId,
            @NotBlank String resultadoIndividual,
            Map<String, Object> metricas
    ) {
    }
}
