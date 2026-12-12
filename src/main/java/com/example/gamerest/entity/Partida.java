
package com.example.gamerest.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Document(collection = "partidas")
public class Partida {

    @Id
    private String id;

    @Field(value = "videojuego_id", targetType = FieldType.OBJECT_ID)
    private String videojuegoId;

    @Field(value = "temporada_id", targetType = FieldType.OBJECT_ID)
    private String temporadaId;

    @Field(value = "torneo_id", targetType = FieldType.OBJECT_ID)
    private String torneoId;

    private LocalDateTime fecha;

    @Field("duracion_min")
    private Integer duracionMinutos;

    private String modo;

    private String mapa;

    private String resultado;

    private EstadoPartida estado;

    private List<Participante> participantes = new ArrayList<>();

    public enum EstadoPartida {
        EN_CURSO,
        FINALIZADA,
        CANCELADA
    }

    public static class Participante {

        @Field(value = "jugador_id", targetType = FieldType.OBJECT_ID)
        private String jugadorId;

        @Field(value = "equipo_id", targetType = FieldType.OBJECT_ID)
        private String equipoId;

        private String personaje;

        @Field("resultado")
        private String resultadoIndividual;

        private Map<String, Object> metricas;

        public String getJugadorId() {
            return jugadorId;
        }

        public void setJugadorId(String jugadorId) {
            this.jugadorId = jugadorId;
        }

        public String getEquipoId() {
            return equipoId;
        }

        public void setEquipoId(String equipoId) {
            this.equipoId = equipoId;
        }

        public String getPersonaje() {
            return personaje;
        }

        public void setPersonaje(String personaje) {
            this.personaje = personaje;
        }

        public String getResultadoIndividual() {
            return resultadoIndividual;
        }

        public void setResultadoIndividual(String resultadoIndividual) {
            this.resultadoIndividual = resultadoIndividual;
        }

        public Map<String, Object> getMetricas() {
            return metricas;
        }

        public void setMetricas(Map<String, Object> metricas) {
            this.metricas = metricas;
        }
    }

    // Getters y setters

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getVideojuegoId() {
        return videojuegoId;
    }

    public void setVideojuegoId(String videojuegoId) {
        this.videojuegoId = videojuegoId;
    }

    public String getTemporadaId() {
        return temporadaId;
    }

    public void setTemporadaId(String temporadaId) {
        this.temporadaId = temporadaId;
    }

    public String getTorneoId() {
        return torneoId;
    }

    public void setTorneoId(String torneoId) {
        this.torneoId = torneoId;
    }

    public LocalDateTime getFecha() {
        return fecha;
    }

    public void setFecha(LocalDateTime fecha) {
        this.fecha = fecha;
    }

    public Integer getDuracionMinutos() {
        return duracionMinutos;
    }

    public void setDuracionMinutos(Integer duracionMinutos) {
        this.duracionMinutos = duracionMinutos;
    }

    public String getModo() {
        return modo;
    }

    public void setModo(String modo) {
        this.modo = modo;
    }

    public String getMapa() {
        return mapa;
    }

    public void setMapa(String mapa) {
        this.mapa = mapa;
    }

    public String getResultado() {
        return resultado;
    }

    public void setResultado(String resultado) {
        this.resultado = resultado;
    }

    public EstadoPartida getEstado() {
        return estado;
    }

    public void setEstado(EstadoPartida estado) {
        this.estado = estado;
    }

    public List<Participante> getParticipantes() {
        return participantes;
    }

    public void setParticipantes(List<Participante> participantes) {
        this.participantes = participantes;
    }
}
