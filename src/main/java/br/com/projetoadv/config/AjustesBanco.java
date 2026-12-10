package br.com.projetoadv.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import lombok.RequiredArgsConstructor;

/**
 * Ajustes de estrutura que o ddl-auto=update nao faz sozinho (ele cria colunas, mas nunca remove).
 * Cada comando e seguro para rodar a cada inicializacao. Substituir por Flyway antes da hospedagem.
 */
@RequiredArgsConstructor
@Component
public class AjustesBanco implements ApplicationRunner {

    private static final List<String> COMANDOS = List.of(
            // Biblioteca: o "papel timbrado padrao" saiu junto com os modelos prontos (2026-12-07)
            "ALTER TABLE IF EXISTS documento DROP COLUMN IF EXISTS timbrado_padrao");

    private final JdbcTemplate jdbc;

    @Override
    public void run(ApplicationArguments args) {
        COMANDOS.forEach(jdbc::execute);
    }
}
