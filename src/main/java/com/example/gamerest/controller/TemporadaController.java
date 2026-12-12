
package com.example.gamerest.controller;

import com.example.gamerest.dto.TemporadaRequest;
import com.example.gamerest.dto.TemporadaResponse;
import com.example.gamerest.entity.Temporada;
import com.example.gamerest.service.TemporadaService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/temporadas")
public class TemporadaController {

    private final TemporadaService temporadaService;

    public TemporadaController(TemporadaService temporadaService) {
        this.temporadaService = temporadaService;
    }

    // Crear temporada
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TemporadaResponse crearTemporada(
            @Valid @RequestBody TemporadaRequest request
    ) {
        return temporadaService.crearTemporada(request);
    }

    // Listar todas las temporadas
    @GetMapping
    public List<TemporadaResponse> listarTemporadas() {
        return temporadaService.listarTemporadas();
    }

    // Buscar temporada por ID
    @GetMapping("/{id}")
    public TemporadaResponse buscarPorId(@PathVariable String id) {
        return temporadaService.buscarPorId(id);
    }

    // Buscar temporadas por estado
    @GetMapping("/estado/{estado}")
    public List<TemporadaResponse> listarPorEstado(
            @PathVariable Temporada.EstadoTemporada estado
    ) {
        return temporadaService.listarPorEstado(estado);
    }

    // Cerrar una temporada
    @PutMapping("/{id}/cerrar")
    public TemporadaResponse cerrarTemporada(@PathVariable String id) {
        return temporadaService.cerrarTemporada(id);
    }

}
