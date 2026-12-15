package com.example.gamerest.config;

import com.example.gamerest.entity.Partida;
import com.example.gamerest.service.RankingService;
import org.springframework.data.mongodb.core.mapping.event.AbstractMongoEventListener;
import org.springframework.data.mongodb.core.mapping.event.AfterSaveEvent;
import org.springframework.stereotype.Component;

// Reacciona a cada partida guardada en MongoDB, venga de donde venga
// (registro directo, cierre de una partida en curso, cambio de estado).
// Así Redis se mantiene al día sin tocar PartidaService.
@Component
public class PartidaEventosListener extends AbstractMongoEventListener<Partida> {

    private final RankingService rankingService;

    public PartidaEventosListener(RankingService rankingService) {
        this.rankingService = rankingService;
    }

    @Override
    public void onAfterSave(AfterSaveEvent<Partida> event) {
        // J-02: solo cuentan las partidas FINALIZADA, una sola vez cada una
        rankingService.registrarPartida(event.getSource());
    }
}
