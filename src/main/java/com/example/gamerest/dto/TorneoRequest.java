package com.example.gamerest.dto;

import com.example.gamerest.entity.Torneo;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
public class TorneoRequest {

    @NotBlank(message = "El nombre es obligatorio")
    private String nombre;

    @NotBlank(message = "El videojuego es obligatorio")
    private String videojuegoId;

    @NotBlank(message = "La temporada es obligatoria")
    private String temporadaId;

    @NotNull(message = "La fecha de inicio es obligatoria")
    private LocalDate fechaInicio;

    @NotNull(message = "La fecha de fin es obligatoria")
    private LocalDate fechaFin;

    @NotNull(message = "El formato es obligatorio")
    private Torneo.Formato formato;

    @NotNull(message = "El tipo de torneo es obligatorio")
    private Torneo.Tipo tipo;
}
