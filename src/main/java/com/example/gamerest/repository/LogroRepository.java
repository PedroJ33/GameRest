package com.example.gamerest.repository;

import com.example.gamerest.entity.Logro;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface LogroRepository extends MongoRepository<Logro, String> {
}
