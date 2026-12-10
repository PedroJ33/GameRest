
package com.example.gamerest.entity;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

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

    @Field("temporada_id")
    private String temporadaId;

    @Field("jugador_id")
    private String jugadorId;

    @Field("videojuego_id")
    private String videojuegoId;

    @Field("partidas_jugadas")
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
