package com.example.gamerest.dto;

import com.example.gamerest.entity.Videojuego;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Getter
@Setter
public class VideojuegoRequest {

    @NotBlank(message = "El título es obligatorio")
    private String titulo;

    @NotBlank(message = "El género es obligatorio")
    private String genero;

    @NotEmpty(message = "Debe existir al menos una plataforma")
    private List<String> plataformas;

    private String desarrolladora;

    private LocalDate fechaLanzamiento;

    @NotEmpty(message = "Debe existir al menos un modo de juego")
    private List<String> modos;

    private Map<String, Object> atributosEspecificos;

    @Valid
    private List<Videojuego.MetricaPartida> metricasPartida;

    private Integer steamAppId;
}
