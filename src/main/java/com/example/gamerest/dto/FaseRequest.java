package com.example.gamerest.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class FaseRequest {

    @NotBlank(message = "El nombre de la fase es obligatorio")
    private String nombre;

    @Valid
    @NotEmpty(message = "La fase debe tener al menos un enfrentamiento")
    private List<EnfrentamientoRequest> enfrentamientos;

    @Getter
    @Setter
    public static class EnfrentamientoRequest {

        @NotBlank(message = "El primer participante es obligatorio")
        private String participanteAId;

        @NotBlank(message = "El segundo participante es obligatorio")
        private String participanteBId;
    }
}
