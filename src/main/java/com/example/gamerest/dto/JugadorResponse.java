package com.example.gamerest.dto;

import com.example.gamerest.entity.Jugador;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class JugadorResponse {

    private String id;
    private String alias;
    private String correo;
    private String pais;
    private LocalDateTime fechaRegistro;
    private List<String> plataformas;
    private List<String> generosFavoritos;
    private Jugador.Estadisticas estadisticas;
    private List<Jugador.LogroJugador> logros;
}