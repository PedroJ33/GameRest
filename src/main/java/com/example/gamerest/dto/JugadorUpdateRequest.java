package com.example.gamerest.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class JugadorUpdateRequest {

    @NotBlank(message = "El alias es obligatorio")
    private String alias;

    @NotBlank(message = "El correo es obligatorio")
    @Email(message = "El correo no tiene un formato válido")
    private String correo;

    private String pais;

    private List<String> plataformas;

    private List<String> generosFavoritos;

    private String password;
}
