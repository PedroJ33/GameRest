package com.example.gamerest.controller;

import com.example.gamerest.dto.FaseRequest;
import com.example.gamerest.dto.GanadorRequest;
import com.example.gamerest.dto.InscripcionRequest;
import com.example.gamerest.dto.AsociarPartidaRequest;
import com.example.gamerest.dto.PosicionResponse;
import com.example.gamerest.dto.TorneoRequest;
import com.example.gamerest.dto.TorneoResponse;
import com.example.gamerest.entity.Torneo;
import com.example.gamerest.service.TorneoService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/torneos")
public class TorneoController {

    private final TorneoService torneoService;

    public TorneoController(TorneoService torneoService) {
        this.torneoService = torneoService;
    }

    // Crear torneo
    @PostMapping
    public ResponseEntity<TorneoResponse> crear(
            @Valid @RequestBody TorneoRequest request
    ) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(torneoService.crear(request));
    }

    // Listar torneos (filtros opcionales: estado, videojuegoId)
    @GetMapping
    public ResponseEntity<List<TorneoResponse>> listar(
            @RequestParam(required = false) Torneo.Estado estado,
            @RequestParam(required = false) String videojuegoId
    ) {
        return ResponseEntity.ok(torneoService.listar(estado, videojuegoId));
    }

    // Consultar torneo por ID
    @GetMapping("/{id}")
    public ResponseEntity<TorneoResponse> buscarPorId(
            @PathVariable String id
    ) {
        return ResponseEntity.ok(torneoService.buscarPorId(id));
    }

    // Actualizar torneo
    @PutMapping("/{id}")
    public ResponseEntity<TorneoResponse> actualizar(
            @PathVariable String id,
            @Valid @RequestBody TorneoRequest request
    ) {
        return ResponseEntity.ok(torneoService.actualizar(id, request));
    }

    // Eliminar torneo
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable String id) {
        torneoService.eliminar(id);
        return ResponseEntity.noContent().build();
    }

    // Iniciar torneo (INSCRIPCIONES -> EN_CURSO)
    @PostMapping("/{id}/iniciar")
    public ResponseEntity<TorneoResponse> iniciar(@PathVariable String id) {
        return ResponseEntity.ok(torneoService.iniciar(id));
    }

    // Finalizar torneo (EN_CURSO -> FINALIZADO). El ganador es opcional: sin
    // él se calcula desde los resultados (final o clasificación)
    @PostMapping("/{id}/finalizar")
    public ResponseEntity<TorneoResponse> finalizar(
            @PathVariable String id,
            @RequestBody(required = false) GanadorOpcionalRequest request
    ) {
        return ResponseEntity.ok(torneoService.finalizar(
                id, request == null ? null : request.ganadorId()));
    }

    public record GanadorOpcionalRequest(String ganadorId) {
    }

    // Programar una fase o ronda con sus enfrentamientos
    @PostMapping("/{id}/fases")
    public ResponseEntity<TorneoResponse> agregarFase(
            @PathVariable String id,
            @Valid @RequestBody FaseRequest request
    ) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(torneoService.agregarFase(id, request));
    }

    // Registrar el ganador de un enfrentamiento
    @PostMapping("/{id}/fases/{orden}/enfrentamientos/{numero}/ganador")
    public ResponseEntity<TorneoResponse> registrarGanadorEnfrentamiento(
            @PathVariable String id,
            @PathVariable Integer orden,
            @PathVariable Integer numero,
            @Valid @RequestBody GanadorRequest request
    ) {
        return ResponseEntity.ok(
                torneoService.registrarGanadorEnfrentamiento(
                        id, orden, numero, request.getGanadorId()
                )
        );
    }

    // Asociar una partida finalizada a un enfrentamiento; el ganador sale de ella
    @PostMapping("/{id}/fases/{orden}/enfrentamientos/{numero}/partida")
    public ResponseEntity<TorneoResponse> asociarPartida(
            @PathVariable String id,
            @PathVariable Integer orden,
            @PathVariable Integer numero,
            @Valid @RequestBody AsociarPartidaRequest request
    ) {
        return ResponseEntity.ok(
                torneoService.asociarPartida(
                        id, orden, numero, request.getPartidaId()
                )
        );
    }

    // Tabla de posiciones del torneo
    @GetMapping("/{id}/clasificacion")
    public ResponseEntity<List<PosicionResponse>> clasificacion(
            @PathVariable String id
    ) {
        return ResponseEntity.ok(torneoService.clasificacion(id));
    }

    // Cancelar torneo (INSCRIPCIONES o EN_CURSO -> CANCELADO)
    @PostMapping("/{id}/cancelar")
    public ResponseEntity<TorneoResponse> cancelar(@PathVariable String id) {
        return ResponseEntity.ok(torneoService.cancelar(id));
    }

    // Inscribir jugador o equipo
    @PostMapping("/{id}/inscritos")
    public ResponseEntity<TorneoResponse> inscribir(
            @PathVariable String id,
            @Valid @RequestBody InscripcionRequest request
    ) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(torneoService.inscribir(id, request.getParticipanteId()));
    }

    // Retirar inscripción
    @DeleteMapping("/{id}/inscritos/{participanteId}")
    public ResponseEntity<TorneoResponse> retirarInscripcion(
            @PathVariable String id,
            @PathVariable String participanteId
    ) {
        return ResponseEntity.ok(
                torneoService.retirarInscripcion(id, participanteId)
        );
    }
}
