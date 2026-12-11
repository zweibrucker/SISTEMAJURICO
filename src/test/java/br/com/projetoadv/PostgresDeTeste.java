package br.com.projetoadv;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * PostgreSQL de verdade, temporario (pasta temporaria, apagado ao terminar), para rodar os mesmos testes
 * no banco da nuvem:  .\mvnw.cmd test -Dbanco=postgres
 * Sem -Dbanco=postgres os testes usam o H2 em memoria, que e mais rapido.
 */
public final class PostgresDeTeste {

    private static EmbeddedPostgres banco;

    private PostgresDeTeste() {}

    public static boolean ativo() {
        return "postgres".equalsIgnoreCase(System.getProperty("banco"));
    }

    public static synchronized String url() {
        if (banco == null) {
            try {
                banco = EmbeddedPostgres.builder().start();
            } catch (IOException e) {
                throw new UncheckedIOException("Nao foi possivel iniciar o PostgreSQL de teste", e);
            }
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                try { banco.close(); } catch (IOException ignorado) { }
            }));
        }
        return banco.getJdbcUrl("postgres", "postgres");
    }
}
