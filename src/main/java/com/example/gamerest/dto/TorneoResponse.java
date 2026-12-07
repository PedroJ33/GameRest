package com.example.gamerest.dto;

import com.example.gamerest.entity.Torneo;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.util.List;

@Getter
@Setter
@AllArgsConstructor
public class TorneoResponse {

    private String id;
    private String nombre;
    private String videojuegoId;
    private String temporadaId;
    private Torneo.Estado estado;
    private LocalDate fechaInicio;
    private LocalDate fechaFin;
    private Torneo.Formato formato;
    private Torneo.Tipo tipo;
    private List<String> inscritos;
    private String ganadorId;
    private List<Torneo.Fase> fases;
}
