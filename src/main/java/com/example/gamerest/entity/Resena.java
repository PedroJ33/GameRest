package com.example.gamerest.entity;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

import java.time.LocalDateTime;

// Opinión de un jugador sobre un videojuego (RF-34). Un jugador tiene
// una sola reseña por videojuego (índice único en ResenaService).
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "reseñas")
public class Resena {

    @Id
    private String id;

    @Field(value = "jugador_id", targetType = FieldType.OBJECT_ID)
    private String jugadorId;

    @Field(value = "videojuego_id", targetType = FieldType.OBJECT_ID)
    private String videojuegoId;

    private Integer calificacion;

    private String comentario;

    private LocalDateTime fecha;
}
