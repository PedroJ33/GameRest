
package com.example.gamerest.dto;

import jakarta.validation.constraints.NotBlank;

public record EquipoRequest(

        @NotBlank(message = "El nombre del equipo es obligatorio")
        String nombre,

        @NotBlank(message = "El tag del equipo es obligatorio")
        String tag,

        @NotBlank(message = "El país es obligatorio")
        String pais,

        @NotBlank(message = "El ID del capitán es obligatorio")
        String capitanId

) {
}
