package com.example.gamerest.dto;

import jakarta.validation.constraints.NotEmpty;

import java.util.Map;

// Marcador parcial de una partida en curso (J-03): valores libres por clave,
// por ejemplo {"gamer1": 7, "gamer2": 4} o {"equipoA": 2, "ronda": 5}.
// Las claves enviadas reemplazan a las existentes; el resto se conserva.
public record MarcadorRequest(
        @NotEmpty Map<String, Object> marcador
) {
}
