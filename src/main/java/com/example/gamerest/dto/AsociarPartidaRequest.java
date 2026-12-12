package com.example.gamerest.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AsociarPartidaRequest {

    // Id de la partida (colección partidas) que decidió el enfrentamiento
    @NotBlank(message = "La partida es obligatoria")
    private String partidaId;
}
