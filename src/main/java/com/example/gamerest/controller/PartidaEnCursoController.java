package com.example.gamerest.controller;

import com.example.gamerest.dto.FinalizarPartidaEnCursoRequest;
import com.example.gamerest.dto.MarcadorRequest;
import com.example.gamerest.dto.PartidaEnCursoRequest;
import com.example.gamerest.dto.PartidaEnCursoResponse;
import com.example.gamerest.dto.PartidaResponse;
import com.example.gamerest.service.PartidaEnCursoService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// J-03 / RF-37: partidas en curso, guardadas en Redis hasta que terminan
@RestController
@RequestMapping("/api/partidas/en-curso")
public class PartidaEnCursoController {

    private final PartidaEnCursoService servicio;

    public PartidaEnCursoController(PartidaEnCursoService servicio) {
        this.servicio = servicio;
    }

    @PostMapping
    public ResponseEntity<PartidaEnCursoResponse> iniciar(@Valid @RequestBody PartidaEnCursoRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(servicio.iniciar(request));
    }

    @GetMapping
    public List<PartidaEnCursoResponse> listar(@RequestParam(required = false) String videojuegoId) {
        return servicio.listar(videojuegoId);
    }

    @GetMapping("/{id}")
    public PartidaEnCursoResponse consultar(@PathVariable String id) {
        return servicio.consultar(id);
    }

    @PutMapping("/{id}/marcador")
    public PartidaEnCursoResponse actualizarMarcador(
            @PathVariable String id, @Valid @RequestBody MarcadorRequest request) {
        return servicio.actualizarMarcador(id, request);
    }

    // Termina la partida y la registra en MongoDB como FINALIZADA
    @PostMapping("/{id}/finalizar")
    public ResponseEntity<PartidaResponse> finalizar(
            @PathVariable String id, @Valid @RequestBody FinalizarPartidaEnCursoRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(servicio.finalizar(id, request));
    }

    // Descarta la partida sin registrarla
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> cancelar(@PathVariable String id) {
        servicio.cancelar(id);
        return ResponseEntity.noContent().build();
    }
}
