package com.example.gamerest.controller;

import com.example.gamerest.dto.VideojuegoRequest;
import com.example.gamerest.dto.VideojuegoResponse;
import com.example.gamerest.service.VideojuegoService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import com.example.gamerest.service.SteamService;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;

@RestController
@RequestMapping("/api/videojuegos")
public class VideojuegoController {

    private final VideojuegoService videojuegoService;
    private final SteamService steamService;

    public VideojuegoController(
            VideojuegoService videojuegoService,
            SteamService steamService
    ) {
        this.videojuegoService = videojuegoService;
        this.steamService = steamService;
    }

    // Registrar videojuego
    @PostMapping
    public ResponseEntity<VideojuegoResponse> registrar(
            @Valid @RequestBody VideojuegoRequest request
    ) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(videojuegoService.registrar(request));
    }

    // Listar videojuegos
    @GetMapping
    public ResponseEntity<List<VideojuegoResponse>> listar() {
        return ResponseEntity.ok(videojuegoService.listar());
    }

    // Consultar videojuego por ID
    @GetMapping("/{id}")
    public ResponseEntity<VideojuegoResponse> buscarPorId(
            @PathVariable String id
    ) {
        return ResponseEntity.ok(videojuegoService.buscarPorId(id));
    }

    // Actualizar videojuego
    @PutMapping("/{id}")
    public ResponseEntity<VideojuegoResponse> actualizar(
            @PathVariable String id,
            @Valid @RequestBody VideojuegoRequest request
    ) {
        return ResponseEntity.ok(
                videojuegoService.actualizar(id, request)
        );
    }

    // Desactivar videojuego
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> desactivar(
            @PathVariable String id
    ) {
        videojuegoService.desactivar(id);
        return ResponseEntity.noContent().build();
    }
    @GetMapping("/genero/{genero}")
    public ResponseEntity<List<VideojuegoResponse>> filtrarPorGenero(
            @PathVariable String genero
    ) {
        return ResponseEntity.ok(
                videojuegoService.filtrarPorGenero(genero)
        );
    }

    @GetMapping("/plataforma/{plataforma}")
    public ResponseEntity<List<VideojuegoResponse>> filtrarPorPlataforma(
            @PathVariable String plataforma
    ) {
        return ResponseEntity.ok(
                videojuegoService.filtrarPorPlataforma(plataforma)
        );
    }

    @GetMapping("/desarrolladora/{desarrolladora}")
    public ResponseEntity<List<VideojuegoResponse>> filtrarPorDesarrolladora(
            @PathVariable String desarrolladora
    ) {
        return ResponseEntity.ok(
                videojuegoService.filtrarPorDesarrolladora(desarrolladora)
        );
    }

    // Consultar información de un videojuego en Steam
    @GetMapping("/steam/{steamAppId}")
    public ResponseEntity<JsonNode> consultarSteam(
            @PathVariable Integer steamAppId
    ) {
        return ResponseEntity.ok(
                steamService.consultarVideojuego(steamAppId)
        );
    }
    @PostMapping("/steam/{steamAppId}/importar")
    public ResponseEntity<VideojuegoResponse> importarDesdeSteam(
            @PathVariable Integer steamAppId
    ) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(videojuegoService.importarDesdeSteam(steamAppId));
    }
}
