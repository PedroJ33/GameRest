package com.example.gamerest.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class LoginResponse {

    private String mensaje;
    private String token;
    private String tipo;
    private JugadorResponse jugador;
}
