package com.example.gamerest.controller;

import com.example.gamerest.dto.LogroRequest;
import com.example.gamerest.dto.LogroResponse;
import com.example.gamerest.service.LogroService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/logros")
public class LogroController {

    private final LogroService logroService;

    public LogroController(LogroService logroService) {
        this.logroService = logroService;
    }

    // Crear logro
    @PostMapping
    public ResponseEntity<LogroResponse> crear(
            @Valid @RequestBody LogroRequest request
    ) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(logroService.crear(request));
    }

    // Listar el catálogo de logros
    @GetMapping
    public ResponseEntity<List<LogroResponse>> listar() {
        return ResponseEntity.ok(logroService.listar());
    }

    // Consultar logro por ID
    @GetMapping("/{id}")
    public ResponseEntity<LogroResponse> buscarPorId(@PathVariable String id) {
        return ResponseEntity.ok(logroService.buscarPorId(id));
    }

    // Actualizar logro
    @PutMapping("/{id}")
    public ResponseEntity<LogroResponse> actualizar(
            @PathVariable String id,
            @Valid @RequestBody LogroRequest request
    ) {
        return ResponseEntity.ok(logroService.actualizar(id, request));
    }

    // Eliminar logro (también se retira de los jugadores que lo tenían)
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable String id) {
        logroService.eliminar(id);
        return ResponseEntity.noContent().build();
    }
}
