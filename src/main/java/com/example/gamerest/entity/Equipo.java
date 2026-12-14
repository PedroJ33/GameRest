
package com.example.gamerest.entity;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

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

    // Referencia a jugadores._id
    @Field(value = "capitan_id", targetType = FieldType.OBJECT_ID)
    private String capitanId;

    @Field("fecha_creacion")
    private LocalDateTime fechaCreacion;

    private List<Miembro> miembros = new ArrayList<>();

    private Estadisticas estadisticas = new Estadisticas();

    // Solicitudes de ingreso (RF-33)
    private List<Solicitud> solicitudes = new ArrayList<>();

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Miembro {

        // Referencia a jugadores._id
        @Field(value = "jugador_id", targetType = FieldType.OBJECT_ID)
        private String jugadorId;

        private String rol;

        @Field("fecha_ingreso")
        private LocalDateTime fechaIngreso;

        @Field("fecha_salida")
        private LocalDateTime fechaSalida;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Solicitud {

        // Referencia a jugadores._id del solicitante
        @Field(value = "jugador_id", targetType = FieldType.OBJECT_ID)
        private String jugadorId;

        private Estado estado;

        @Field("fecha_solicitud")
        private LocalDateTime fechaSolicitud;

        @Field("fecha_respuesta")
        private LocalDateTime fechaRespuesta;

        public enum Estado {
            PENDIENTE,
            ACEPTADA,
            RECHAZADA
        }
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Estadisticas {

        @Field("partidas_jugadas")
        private Integer partidasJugadas = 0;

        private Integer victorias = 0;

        private Integer derrotas = 0;

        @Field("torneos_ganados")
        private Integer torneosGanados = 0;
    }
}
