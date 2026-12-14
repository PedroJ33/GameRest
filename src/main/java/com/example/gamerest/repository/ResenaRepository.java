package com.example.gamerest.repository;

import com.example.gamerest.entity.Resena;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface ResenaRepository extends MongoRepository<Resena, String> {
}
