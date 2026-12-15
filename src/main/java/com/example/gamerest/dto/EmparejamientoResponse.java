package com.example.gamerest.dto;

import java.util.List;

// Estado de un jugador en el emparejamiento (J-05).
// estado: EN_COLA (esperando), EMPAREJADO (ya tiene partida en curso) o LIBRE.
public record EmparejamientoResponse(
        String estado,
        String videojuegoId,
        String modo,
        Long posicion,
        Long esperaSegundos,
        Integer jugadoresEnCola,
        PartidaEnCursoResponse partida
) {

    // Jugador en espera dentro de una cola
    public record EnEspera(
            String jugadorId,
            String alias,
            double puntajeHabilidad,
            long esperaSegundos
    ) {
    }

    // Resultado de emparejar toda una cola
    public record Ronda(
            int partidasCreadas,
            List<PartidaEnCursoResponse> partidas,
            int jugadoresEnEspera
    ) {
    }
}
