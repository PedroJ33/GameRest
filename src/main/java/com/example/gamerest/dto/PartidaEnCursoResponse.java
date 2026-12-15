package com.example.gamerest.dto;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

// Estado de una partida que se está jugando (J-03)
public record PartidaEnCursoResponse(
        String id,
        String videojuegoId,
        String temporadaId,
        String torneoId,
        String modo,
        String mapa,
        LocalDateTime inicio,
        long tiempoTranscurridoSegundos,
        List<PartidaEnCursoRequest.Participante> participantes,
        Map<String, Object> marcador
) {
}
