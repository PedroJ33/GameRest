
package com.example.gamerest.dto;

import com.example.gamerest.entity.Partida;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public record PartidaResponse(

        String id,

        String videojuegoId,

        String temporadaId,

        String torneoId,

        LocalDateTime fecha,

        Integer duracionMinutos,

        String modo,

        String mapa,

        String resultado,

        Partida.EstadoPartida estado,

        List<ParticipanteResponse> participantes

) {

    public record ParticipanteResponse(

            String jugadorId,

            String equipoId,

            String personaje,

            String resultadoIndividual,

            Map<String, Object> metricas

    ) {
    }
}
