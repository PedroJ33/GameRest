package com.example.gamerest.entity;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

// Catálogo de logros (RF-29). Los jugadores guardan solo la referencia
// al logro obtenido (Jugador.logros).
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "logros")
public class Logro {

    @Id
    private String id;

    // Único sin distinguir mayúsculas (índice creado en LogroService)
    private String nombre;

    private String descripcion;

    private Condicion condicion;

    private Integer puntos;

    // Condición estructurada para evaluarla automáticamente (RF-30):
    // el jugador obtiene el logro cuando su estadística alcanza el valor.
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Condicion {

        @NotNull(message = "El tipo de condición es obligatorio")
        private TipoCondicion tipo;

        @NotNull(message = "El valor objetivo es obligatorio")
        @Positive(message = "El valor objetivo debe ser mayor que 0")
        @Field("valor_objetivo")
        private Integer valorObjetivo;
    }

    // Estadística del jugador que se compara con el valor objetivo
    public enum TipoCondicion {
        PARTIDAS_JUGADAS,
        VICTORIAS,
        HORAS_JUGADAS,
        NIVEL,
        PUNTAJE_HABILIDAD,
        TORNEOS_GANADOS
    }
}
