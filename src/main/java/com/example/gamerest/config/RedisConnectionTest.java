package com.example.gamerest.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

// J-01: comprueba al arrancar que la conexión con Redis funciona.
// Si Redis no responde, la aplicación sigue arrancando: MongoDB es la
// fuente de verdad y cada componente de Redis maneja su propio fallo.
// El estado en vivo se consulta en GET /actuator/health (componente "redis").
@Component
public class RedisConnectionTest implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(RedisConnectionTest.class);

    private final StringRedisTemplate redis;

    public RedisConnectionTest(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public void run(String... args) {
        try {
            String respuesta = redis.execute(RedisConnection::ping);
            log.info("GAMEREST - CONEXION CON REDIS: {} (CONEXION EXITOSA)", respuesta);
        } catch (Exception e) {
            log.error("ERROR AL CONECTAR CON REDIS: {}", e.toString());
        }
    }
}
