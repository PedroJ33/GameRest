package com.example.gamerest.dto;

import com.example.gamerest.entity.Videojuego;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Getter
@Setter
@AllArgsConstructor
public class VideojuegoResponse {

    private String id;
    private String titulo;
    private String genero;
    private List<String> plataformas;
    private String desarrolladora;
    private LocalDate fechaLanzamiento;
    private List<String> modos;
    private Map<String, Object> atributosEspecificos;
    private List<Videojuego.MetricaPartida> metricasPartida;
    private Integer steamAppId;
    private Boolean activo;
}
