package com.example.gamerest.config;

import com.example.gamerest.service.ReporteCache;
import org.springframework.data.mongodb.core.mapping.event.AbstractMongoEventListener;
import org.springframework.data.mongodb.core.mapping.event.AfterDeleteEvent;
import org.springframework.data.mongodb.core.mapping.event.AfterSaveEvent;
import org.springframework.stereotype.Component;

// J-06 / RF-40: al guardar o borrar un documento se invalidan los reportes
// que leen su colección. Las escrituras con MongoTemplate.update* no
// generan estos eventos; para ellas rige el TTL de la caché.
@Component
public class ReporteCacheListener extends AbstractMongoEventListener<Object> {

    private final ReporteCache reporteCache;

    public ReporteCacheListener(ReporteCache reporteCache) {
        this.reporteCache = reporteCache;
    }

    @Override
    public void onAfterSave(AfterSaveEvent<Object> event) {
        reporteCache.invalidar(event.getCollectionName());
    }

    @Override
    public void onAfterDelete(AfterDeleteEvent<Object> event) {
        reporteCache.invalidar(event.getCollectionName());
    }
}
