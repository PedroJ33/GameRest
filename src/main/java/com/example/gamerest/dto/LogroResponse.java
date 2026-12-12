package com.example.gamerest.dto;

import com.example.gamerest.entity.Logro;

public record LogroResponse(
        String id,
        String nombre,
        String descripcion,
        Logro.Condicion condicion,
        Integer puntos
) {
}
