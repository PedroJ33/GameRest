
package com.example.gamerest.dto;

import jakarta.validation.constraints.NotBlank;

public record MiembroEquipoRequest(

        @NotBlank(message = "El ID del jugador es obligatorio")
        String jugadorId,

        @NotBlank(message = "El rol del integrante es obligatorio")
        String rol

) {
}

