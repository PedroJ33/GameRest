
package com.example.gamerest.dto;

import jakarta.validation.constraints.NotBlank;

public record CambiarCapitanRequest(

        @NotBlank(message = "El ID del nuevo capitán es obligatorio")
        String nuevoCapitanId

) {
}

