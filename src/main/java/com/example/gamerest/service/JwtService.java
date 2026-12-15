package com.example.gamerest.service;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;

@Service
public class JwtService {

    // Clave secreta de desarrollo.
    // En producción debe guardarse en una variable de entorno.
    private static final String SECRET =
            "GameRestClaveSecretaJWT2026SeguraParaDesarrollo123456";

    // Tiempo de expiración: 24 horas
    private static final long EXPIRATION_TIME =
            1000L * 60 * 60 * 24;

    private final SecretKey secretKey =
            Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));

    // Generar token para un jugador
    public String generarToken(String jugadorId, String correo) {

        Date fechaActual = new Date();

        Date fechaExpiracion =
                new Date(fechaActual.getTime() + EXPIRATION_TIME);

        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(jugadorId)
                .claim("correo", correo)
                .issuedAt(fechaActual)
                .expiration(fechaExpiracion)
                .signWith(secretKey)
                .compact();
    }

    // Extraer ID del jugador
    public String extraerJugadorId(String token) {
        return extraerClaims(token).getSubject();
    }

    // Id único del token (jti): identifica la sesión en Redis (J-04)
    public String extraerSesionId(String token) {
        return extraerClaims(token).getId();
    }

    // Validar token
    public boolean validarToken(String token) {
        try {
            extraerClaims(token);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    // Obtener información del token
    private Claims extraerClaims(String token) {

        return Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
