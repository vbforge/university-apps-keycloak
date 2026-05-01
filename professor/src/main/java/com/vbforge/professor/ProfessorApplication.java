package com.vbforge.professor;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

// @SpringBootApplication already enables component scanning, entity scanning,
// and JPA repositories for the entire com.vbforge.professor package tree.
// No extra annotations needed.
@SpringBootApplication
public class ProfessorApplication {

    public static void main(String[] args) {
        SpringApplication.run(ProfessorApplication.class, args);
    }
}