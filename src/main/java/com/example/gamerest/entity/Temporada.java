
package com.example.gamerest.entity;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "temporadas")
public class Temporada {

    @Id
    private String id;

    @NotBlank(message = "El nombre de la temporada es obligatorio")
    private String nombre;

    @NotNull(message = "La fecha de inicio es obligatoria")
    @Field("fecha_inicio")
    private LocalDate fechaInicio;

    @NotNull(message = "La fecha de finalización es obligatoria")
    @Field("fecha_fin")
    private LocalDate fechaFin;

    @NotNull(message = "El estado de la temporada es obligatorio")
    private EstadoTemporada estado = EstadoTemporada.ACTIVA;

    public enum EstadoTemporada {
        ACTIVA,
        FINALIZADA
    }
}
