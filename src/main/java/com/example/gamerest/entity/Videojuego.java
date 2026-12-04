package com.example.gamerest.entity;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "videojuegos")
public class Videojuego {

    @Id
    private String id;

    @NotBlank(message = "El título es obligatorio")
    private String titulo;

    @NotBlank(message = "El género es obligatorio")
    private String genero;

    @NotEmpty(message = "Debe existir al menos una plataforma")
    private List<String> plataformas;

    private String desarrolladora;

    @Field("fecha_lanzamiento")
    private LocalDate fechaLanzamiento;

    @NotEmpty(message = "Debe existir al menos un modo de juego")
    private List<String> modos;

    @Field("atributos_especificos")
    private Map<String, Object> atributosEspecificos;

    @Valid
    @Field("metricas_partida")
    private List<MetricaPartida> metricasPartida;

    @Field("steam_app_id")
    private Integer steamAppId;

    private Boolean activo = true;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MetricaPartida {

        @NotBlank(message = "El nombre de la métrica es obligatorio")
        private String nombre;

        private TipoMetrica tipo;

        private Boolean obligatoria;
    }

    public enum TipoMetrica {
        NUMERO,
        TEXTO,
        TIEMPO,
        PORCENTAJE
    }
}
