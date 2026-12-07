package com.example.gamerest.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class GanadorRequest {

    // Id del jugador o equipo ganador (del torneo o de un enfrentamiento)
    @NotBlank(message = "El ganador es obligatorio")
    private String ganadorId;
}
