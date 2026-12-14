package com.example.gamerest.dto;

import com.example.gamerest.entity.Logro;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class LogroRequest {

    @NotBlank(message = "El nombre es obligatorio")
    private String nombre;

    @NotBlank(message = "La descripción es obligatoria")
    private String descripcion;

    @Valid
    @NotNull(message = "La condición es obligatoria")
    private Logro.Condicion condicion;

    @NotNull(message = "Los puntos son obligatorios")
    @Positive(message = "Los puntos deben ser mayores que 0")
    private Integer puntos;
}
