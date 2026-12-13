package com.example.gamerest.controller;

import com.example.gamerest.dto.RankingEntradaResponse;
import com.example.gamerest.service.RankingService;
import com.example.gamerest.service.RankingService.Tipo;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// J-02 / RF-36: rankings en vivo por videojuego, temporada o torneo.
// {tipo} = videojuego | temporada | torneo; {id} = id de ese documento.
@RestController
@RequestMapping("/api/rankings/{tipo}/{id}")
public class RankingController {

    private final RankingService rankingService;

    public RankingController(RankingService rankingService) {
        this.rankingService = rankingService;
    }

    // Top N
    @GetMapping
    public List<RankingEntradaResponse> top(
            @PathVariable String tipo,
            @PathVariable String id,
            @RequestParam(defaultValue = "10") int limite) {
        return rankingService.top(Tipo.desde(tipo), id, limite);
    }

    // Posición de un jugador
    @GetMapping("/jugadores/{jugadorId}")
    public RankingEntradaResponse posicion(
            @PathVariable String tipo,
            @PathVariable String id,
            @PathVariable String jugadorId) {
        return rankingService.posicion(Tipo.desde(tipo), id, jugadorId);
    }

    // Recalcular desde las partidas de MongoDB (requiere sesión)
    @PostMapping("/reconstruir")
    public List<RankingEntradaResponse> reconstruir(
            @PathVariable String tipo,
            @PathVariable String id,
            @RequestParam(defaultValue = "10") int limite) {
        return rankingService.reconstruir(Tipo.desde(tipo), id, limite);
    }
}
