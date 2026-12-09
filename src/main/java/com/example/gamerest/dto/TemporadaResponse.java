
package com.example.gamerest.dto;

import com.example.gamerest.entity.Temporada;

import java.time.LocalDate;

public record TemporadaResponse(

        String id,
        String nombre,
        LocalDate fechaInicio,
        LocalDate fechaFin,
        Temporada.EstadoTemporada estado

) {
}

