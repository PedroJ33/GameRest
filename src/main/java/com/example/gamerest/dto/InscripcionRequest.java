package com.example.gamerest.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class InscripcionRequest {

    // Id del jugador (torneo individual) o del equipo (torneo por equipos)
    @NotBlank(message = "El participante es obligatorio")
    private String participanteId;
}
