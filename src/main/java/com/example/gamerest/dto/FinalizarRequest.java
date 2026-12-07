package com.example.gamerest.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class FinalizarRequest {

    // Id del jugador o equipo ganador; debe estar inscrito en el torneo
    @NotBlank(message = "El ganador es obligatorio")
    private String ganadorId;
}
