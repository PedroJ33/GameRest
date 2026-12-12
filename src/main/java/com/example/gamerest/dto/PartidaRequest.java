
package com.example.gamerest.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import com.example.gamerest.entity.Partida;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public record PartidaRequest(

        @NotBlank
        String videojuegoId,

        String temporadaId,

        String torneoId,

        @NotNull
        LocalDateTime fecha,

        @NotNull
        @Positive
        Integer duracionMinutos,

        @NotBlank
        String modo,

        String mapa,

        String resultado,

        @NotNull
        Partida.EstadoPartida estado,

        @NotEmpty
        List<@Valid ParticipanteRequest> participantes

) {

    public record ParticipanteRequest(

            @NotBlank
            String jugadorId,

            String equipoId,

            String personaje,

            String resultadoIndividual,

            Map<String, Object> metricas

    ) {
    }
}
