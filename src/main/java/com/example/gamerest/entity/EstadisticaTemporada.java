
package com.example.gamerest.entity;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

import java.util.HashMap;
import java.util.Map;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "estadisticas_temporada")
public class EstadisticaTemporada {

    @Id
    private String id;

    @Field(value = "temporada_id", targetType = FieldType.OBJECT_ID)
    private String temporadaId;

    @Field(value = "jugador_id", targetType = FieldType.OBJECT_ID)
    private String jugadorId;

    @Field(value = "videojuego_id", targetType = FieldType.OBJECT_ID)
    private String videojuegoId;

    @Field("partidas")
    private Integer partidasJugadas = 0;

    private Integer victorias = 0;

    private Integer derrotas = 0;

    @Field("porcentaje_victorias")
    private Double porcentajeVictorias = 0.0;

    @Field("puntaje_habilidad")
    private Double puntajeHabilidad = 0.0;

    @Field("metricas_promedio")
    private Map<String, Double> metricasPromedio = new HashMap<>();
}
