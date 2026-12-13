package com.example.gamerest.entity;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "torneos")
public class Torneo {

    @Id
    private String id;

    private String nombre;

    // Referencia a videojuegos._id
    @Field(value = "videojuego_id", targetType = FieldType.OBJECT_ID)
    private String videojuegoId;

    // Referencia a temporadas._id
    @Field(value = "temporada_id", targetType = FieldType.OBJECT_ID)
    private String temporadaId;

    private Estado estado = Estado.INSCRIPCIONES;

    @Field("fecha_inicio")
    private LocalDate fechaInicio;

    @Field("fecha_fin")
    private LocalDate fechaFin;

    private Formato formato;

    // INDIVIDUAL: ids de jugadores. EQUIPOS: ids de equipos.
    private Tipo tipo;

    @Field(targetType = FieldType.OBJECT_ID)
    private List<String> inscritos = new ArrayList<>();

    // Fases o rondas programadas, en orden (RF-22)
    private List<Fase> fases = new ArrayList<>();

    // Se registra al finalizar el torneo
    @Field(value = "ganador_id", targetType = FieldType.OBJECT_ID)
    private String ganadorId;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Fase {

        private String nombre;

        // Posición de la fase dentro del torneo, empieza en 1
        private Integer orden;

        private List<Enfrentamiento> enfrentamientos = new ArrayList<>();
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Enfrentamiento {

        // Posición dentro de la fase, empieza en 1
        private Integer numero;

        @Field(value = "participante_a_id", targetType = FieldType.OBJECT_ID)
        private String participanteAId;

        @Field(value = "participante_b_id", targetType = FieldType.OBJECT_ID)
        private String participanteBId;

        @Field(value = "ganador_id", targetType = FieldType.OBJECT_ID)
        private String ganadorId;

        // Referencia a partidas._id; de ahí sale el ganador (D-05)
        @Field(value = "partida_id", targetType = FieldType.OBJECT_ID)
        private String partidaId;

        public Enfrentamiento(
                Integer numero, String participanteAId,
                String participanteBId, String ganadorId
        ) {
            this(numero, participanteAId, participanteBId, ganadorId, null);
        }
    }

    public enum Estado {
        INSCRIPCIONES,
        EN_CURSO,
        FINALIZADO,
        CANCELADO
    }

    public enum Formato {
        LIGA,
        ELIMINACION_DIRECTA
    }

    public enum Tipo {
        INDIVIDUAL,
        EQUIPOS
    }
}
