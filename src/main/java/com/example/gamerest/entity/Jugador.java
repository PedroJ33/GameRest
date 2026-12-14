package com.example.gamerest.entity;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "jugadores")
public class Jugador {

    @Id
    private String id;

    @NotBlank(message = "El alias es obligatorio")
    private String alias;

    @Email(message = "El correo no tiene un formato válido")
    @NotBlank(message = "El correo es obligatorio")
    private String correo;

    @NotBlank(message = "La contraseña es obligatoria")
    @Field("password_hash")
    private String passwordHash;

    private String pais;

    @Field("fecha_registro")
    private LocalDateTime fechaRegistro;

    private List<String> plataformas = new ArrayList<>();

    @Field("generos_favoritos")
    private List<String> generosFavoritos = new ArrayList<>();

    private Estadisticas estadisticas = new Estadisticas();

    private List<LogroJugador> logros = new ArrayList<>();

    // Referencias a jugadores._id
    @Field(targetType = FieldType.OBJECT_ID)
    private List<String> siguiendo = new ArrayList<>();

    // Estadísticas globales del jugador
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Estadisticas {

        @Field("partidas_jugadas")
        private Integer partidasJugadas = 0;

        private Integer victorias = 0;

        private Integer derrotas = 0;

        @Field("horas_jugadas")
        private Double horasJugadas = 0.0;

        private Integer nivel = 1;

        @Field("puntaje_habilidad")
        private Double puntajeHabilidad = 0.0;

        @Field("torneos_ganados")
        private Integer torneosGanados = 0;
    }

    // Logros obtenidos por el jugador
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LogroJugador {

        // Referencia a logros._id, guardada como ObjectId igual que el _id
        @Field(value = "logro_id", targetType = FieldType.OBJECT_ID)
        private String logroId;

        @Field("fecha_obtencion")
        private LocalDateTime fechaObtencion;
    }
}
