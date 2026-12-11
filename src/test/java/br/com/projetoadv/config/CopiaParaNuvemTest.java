package br.com.projetoadv.config;

import br.com.projetoadv.PostgresDeTeste;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Copia do H2 para o PostgreSQL (so roda com -Dbanco=postgres).
 * Ensaio com um banco de verdade, sem sair do computador:
 *   .\mvnw.cmd test -Dbanco=postgres -Dtest=CopiaParaNuvemTest -Dcopia.origem=C:/caminho/copia-do-banco
 * (caminho do .mv.db sem a extensao; use uma copia, o arquivo e aberto so para leitura).
 */
class CopiaParaNuvemTest {

    private static final AtomicInteger BANCOS = new AtomicInteger();

    @Test
    void copiaTudoComOsMesmosIdsEContinuaNumerando() throws Exception {
        assumeTrue(PostgresDeTeste.ativo(), "so com -Dbanco=postgres");
        Path pasta = Path.of("target", "copia-teste");
        Files.createDirectories(pasta);
        Files.deleteIfExists(pasta.resolve("origem.mv.db"));
        String urlH2 = "jdbc:h2:file:" + pasta.resolve("origem").toAbsolutePath().toString().replace('\\', '/');
        Flyway.configure().dataSource(urlH2, "sa", "").locations("classpath:db/migration/h2").load().migrate();

        try (Connection h2 = DriverManager.getConnection(urlH2, "sa", ""); Statement s = h2.createStatement()) {
            s.execute("insert into usuario (id, ativo, gestor, email, nome, senha_hash, perfil) values (7, true, true, 'a@x.local', 'Ana', 'h', 'ADVOGADO')");
            s.execute("insert into cliente (id, criado_em, nome, tipo, observacoes) values (40, now(), 'José da Conceição', 'PF', 'Ação revisional')");
            s.execute("insert into processo (id, cliente_id, criado_em, numero, status) values (12, 40, now(), '0000001-00.2026.8.26.0100', 'ATIVO')");
            s.execute("insert into tarefa (id, atribuidoa_id, criada_em, titulo, prioridade, status, prazo) values (90, 7, now(), 'Contestação', 'ALTA', 'PENDENTE', date '2027-01-25')");
            s.execute("insert into tarefa_participante (tarefa_id, usuario_id) values (90, 7)");
            s.execute("insert into contrato_honorarios (id, cliente_id, tipo, descricao, valor, parcelas, criado_em) values (3, 40, 'FIXO', 'Inicial', 1500.00, 3, now())");
            s.execute("insert into lancamento (id, cliente_id, contrato_id, criado_em, descricao, valor, vencimento, categoria, tipo) values (55, 40, 3, now(), 'Parcela 1/3', 500.00, date '2027-02-01', 'HONORARIOS', 'ENTRADA')");
            s.execute("insert into publicacao (id, djen_id, data, lida, criado_em, tarefa_id, texto) values (2, 123, date '2026-12-10', true, now(), 90, 'Intimação: prazo de 15 dias')");
            s.execute("insert into configuracao (chave, valor) values ('datajud.chave', 'abc')");
            s.execute("insert into historico (id, quando, acao, entidade, descricao) values (300, now(), 'CRIOU', 'CLIENTE', 'Cliente José')");
            // Tabela antiga de antes do Flyway: vazia e ignorada; com dados, bloquearia a copia
            s.execute("create table comentario (id bigint primary key, texto varchar(100))");
            // Coluna antiga vazia: ignorada
            s.execute("alter table cliente add column endereco varchar(255)");
        }
        Map<String, Long> linhas = copiarPara(urlH2, novoBancoPostgres());
        assertEquals(1L, linhas.get("cliente"));
        assertEquals(1L, linhas.get("tarefa_participante"));
        assertEquals(0L, linhas.get("evento"));

        // Uma segunda copia para o mesmo banco e recusada (ja tem dados)
        String destino = novoBancoPostgres();
        copiarPara(urlH2, destino);
        SQLException e = assertThrows(SQLException.class, () -> copiarPara(urlH2, destino));
        assertTrue(e.getMessage().contains("ja tem dados"), e.getMessage());

        try (Connection h2 = DriverManager.getConnection(urlH2, "sa", ""); Statement s = h2.createStatement()) {
            s.execute("insert into comentario values (1, 'antigo')");
        }
        e = assertThrows(SQLException.class, () -> copiarPara(urlH2, novoBancoPostgres()));
        assertTrue(e.getMessage().contains("comentario"), e.getMessage());

        // Coluna antiga com dados tambem interrompe
        try (Connection h2 = DriverManager.getConnection(urlH2, "sa", ""); Statement s = h2.createStatement()) {
            s.execute("delete from comentario");
            s.execute("update cliente set endereco = 'Rua A'");
        }
        e = assertThrows(SQLException.class, () -> copiarPara(urlH2, novoBancoPostgres()));
        assertTrue(e.getMessage().contains("cliente.endereco"), e.getMessage());

        try (Connection pg = DriverManager.getConnection(destino); Statement s = pg.createStatement()) {
            var r = s.executeQuery("select nome, tipo, observacoes from cliente where id = 40");
            assertTrue(r.next());
            assertEquals("José da Conceição", r.getString(1));
            assertEquals("PF", r.getString(2));
            assertEquals("Ação revisional", r.getString(3));
            r = s.executeQuery("select tarefa_id from publicacao where djen_id = 123");
            assertTrue(r.next());
            assertEquals(90, r.getLong(1));
            // O proximo cliente novo recebe um id depois do maior copiado
            r = s.executeQuery("insert into cliente (criado_em, nome, tipo) values (now(), 'Novo', 'PJ') returning id");
            assertTrue(r.next());
            assertTrue(r.getLong(1) > 40);
        }
    }

    /** De um PostgreSQL para outro (ex.: Neon de Sao Paulo para o Neon ao lado da hospedagem), com arquivos. */
    @Test
    void copiaDePostgresParaPostgresEImportaArquivos() throws Exception {
        assumeTrue(PostgresDeTeste.ativo(), "so com -Dbanco=postgres");
        String origem = novoBancoPostgres();
        try (Connection c = DriverManager.getConnection(origem); Statement s = c.createStatement()) {
            s.execute("insert into usuario (id, ativo, gestor, email, nome, senha_hash, perfil) values (3, true, true, 'b@x.local', 'Bia', 'h', 'ADVOGADO')");
            s.execute("insert into cliente (id, criado_em, nome, tipo) values (8, now(), 'Cliente Ç', 'PF')");
            s.execute("insert into anexo (id, cliente_id, enviado_em, tamanho, nome_armazenado, nome_original) values (1, 8, now(), 3, 'abc-123', 'a.pdf')");
            s.execute("insert into arquivo_conteudo (nome_armazenado, conteudo, tamanho, criado_em) values ('ja-no-banco', '\\x0102'::bytea, 2, now())");
        }
        String destino = novoBancoPostgres();
        Map<String, Long> linhas;
        try (Connection o = DriverManager.getConnection(origem); Connection d = DriverManager.getConnection(destino)) {
            linhas = CopiaParaNuvem.copiar(o, d);
        }
        assertEquals(1L, linhas.get("cliente"));
        assertEquals(1L, linhas.get("arquivo_conteudo"));

        // Pasta com o arquivo do anexo e um arquivo sem registro (ignorado)
        Path pasta = Files.createDirectories(Path.of("target", "copia-teste", "arquivos-" + System.nanoTime()));
        Files.write(pasta.resolve("abc-123"), new byte[]{7, 8, 9});
        Files.write(pasta.resolve("sobra"), new byte[]{1});
        try (Connection d = DriverManager.getConnection(destino); Statement s = d.createStatement()) {
            Map<String, Integer> resumo = CopiaParaNuvem.importarArquivos(pasta, d);
            assertEquals(1, resumo.get("levados"));
            assertEquals(1, resumo.get("sem_registro_ignorados"));
            assertEquals(0, CopiaParaNuvem.importarArquivos(pasta, d).get("levados")); // repetir nao duplica
            var r = s.executeQuery("select conteudo from arquivo_conteudo where nome_armazenado = 'abc-123'");
            assertTrue(r.next());
            assertArrayEquals(new byte[]{7, 8, 9}, r.getBytes(1));
        }
    }

    /** Ensaio opcional com uma copia de um banco real (-Dcopia.origem=...). */
    @Test
    void ensaioComUmBancoReal() throws Exception {
        String origem = System.getProperty("copia.origem");
        assumeTrue(PostgresDeTeste.ativo() && origem != null && !origem.isBlank(), "so com -Dbanco=postgres -Dcopia.origem=...");
        Map<String, Long> linhas = copiarPara("jdbc:h2:file:" + origem.replace('\\', '/') + ";ACCESS_MODE_DATA=r", novoBancoPostgres());
        System.out.println("ENSAIO DA COPIA (linhas por tabela): " + linhas);
    }

    private static Map<String, Long> copiarPara(String urlH2, String urlPg) throws SQLException {
        try (Connection h2 = DriverManager.getConnection(urlH2, "sa", ""); Connection pg = DriverManager.getConnection(urlPg)) {
            return CopiaParaNuvem.copiar(h2, pg);
        }
    }

    /** Banco PostgreSQL novo e vazio, com a estrutura criada pelo Flyway (igual a um banco novo no Neon). */
    private static String novoBancoPostgres() throws SQLException {
        String base = PostgresDeTeste.url();
        String nome = "copia_" + BANCOS.incrementAndGet() + "_" + System.nanoTime();
        try (Connection c = DriverManager.getConnection(base); Statement s = c.createStatement()) {
            s.execute("create database " + nome);
        }
        String url = base.replace("/postgres?", "/" + nome + "?");
        Flyway.configure().dataSource(url, null, null).locations("classpath:db/migration/postgresql").load().migrate();
        return url;
    }
}
