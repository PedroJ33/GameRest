package com.example.gamerest.entity;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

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
    @Field("videojuego_id")
    private String videojuegoId;

    // Referencia a temporadas._id
    @Field("temporada_id")
    private String temporadaId;

    private Estado estado = Estado.INSCRIPCIONES;

    @Field("fecha_inicio")
    private LocalDate fechaInicio;

    @Field("fecha_fin")
    private LocalDate fechaFin;

    private Formato formato;

    // INDIVIDUAL: ids de jugadores. EQUIPOS: ids de equipos.
    private Tipo tipo;

    private List<String> inscritos = new ArrayList<>();

    // Fases o rondas programadas, en orden (RF-22)
    private List<Fase> fases = new ArrayList<>();

    // Se registra al finalizar el torneo
    @Field("ganador_id")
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

        @Field("participante_a_id")
        private String participanteAId;

        @Field("participante_b_id")
        private String participanteBId;

        @Field("ganador_id")
        private String ganadorId;

        // Referencia a partidas._id; de ahí sale el ganador (D-05)
        @Field("partida_id")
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
