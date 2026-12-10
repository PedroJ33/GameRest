
package com.example.gamerest.entity;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import jakarta.validation.constraints.NotBlank;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "equipos")
public class Equipo {

    @Id
    private String id;

    @NotBlank(message = "El nombre del equipo es obligatorio")
    private String nombre;

    @NotBlank(message = "El tag del equipo es obligatorio")
    private String tag;

    @NotBlank(message = "El país es obligatorio")
    private String pais;

    @Field("capitan_id")
    private String capitanId;

    @Field("fecha_creacion")
    private LocalDateTime fechaCreacion;

    private List<Miembro> miembros = new ArrayList<>();

    private Estadisticas estadisticas = new Estadisticas();

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Miembro {

        private String jugadorId;

        private String rol;

        private LocalDateTime fechaIngreso;

        private LocalDateTime fechaSalida;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Estadisticas {

        private Integer partidasJugadas = 0;

        private Integer victorias = 0;

        private Integer derrotas = 0;

        private Integer torneosGanados = 0;
    }
}
