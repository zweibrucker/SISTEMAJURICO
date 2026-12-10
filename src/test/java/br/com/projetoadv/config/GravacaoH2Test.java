package br.com.projetoadv.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;

import static org.assertj.core.api.Assertions.assertThat;

/** Protecao do banco H2 em arquivo contra a reversao depois de um encerramento a forca. */
class GravacaoH2Test {

    @TempDir Path pasta;

    private String url(String nome) {
        return "jdbc:h2:file:" + pasta.resolve(nome).toString().replace('\\', '/');
    }

    private void executar(String url, String... sqls) throws Exception {
        try (var c = DriverManager.getConnection(url, "sa", ""); var s = c.createStatement()) {
            for (String sql : sqls) s.execute(sql);
        }
    }

    private int contar(String url) throws Exception {
        try (var c = DriverManager.getConnection(url, "sa", ""); var s = c.createStatement();
             var r = s.executeQuery("select count(*) from t")) {
            r.next();
            return r.getInt(1);
        }
    }

    @Test
    void arquivoDoBancoPelaUrl() {
        assertThat(GravacaoH2.arquivo("jdbc:h2:file:./data/escritorio;MODE=X").getFileName().toString()).isEqualTo("escritorio.mv.db");
    }

    @Test
    void bancoNovoNaoFazNada() {
        assertThat(new GravacaoH2().proteger(url("nao-existe"), "sa", "")).isEqualTo(GravacaoH2.Situacao.NOVO);
    }

    @Test
    void bancoSaudavelFicaComoEstaEGuardaCopiaBruta() throws Exception {
        String u = url("saudavel");
        executar(u, "create table t(id int, nome varchar(50))", "insert into t values (1, 'Ação'), (2, 'Prazo')");

        assertThat(new GravacaoH2().proteger(u, "sa", "")).isEqualTo(GravacaoH2.Situacao.INTACTO);
        assertThat(contar(u)).isEqualTo(2);
        Path rec = pasta.resolve("recuperacao");
        assertThat(rec.resolve("antes-da-abertura.mv.db")).exists();
        assertThat(rec.resolve("exportacao-1.sql")).doesNotExist(); // nao deixa copias de dados soltas
    }

    @Test
    void reconstruirColocaOsDadosMaisNovosNoLugarEGuardaOAnterior() throws Exception {
        // "mais novo": o que a primeira abertura enxergou
        String novo = url("mais-novo");
        executar(novo, "create table t(id int)", "insert into t values (1), (2), (3)");
        Path exportacao = pasta.resolve("exportacao.sql");
        executar(novo, "SCRIPT TO '" + exportacao.toString().replace('\\', '/') + "'");

        // banco "revertido": versao antiga
        String atual = url("escritorio");
        executar(atual, "create table t(id int)", "insert into t values (1)");
        Path rec = Files.createDirectories(pasta.resolve("recuperacao"));

        GravacaoH2.reconstruir(GravacaoH2.arquivo(atual), exportacao, "sa", "", rec, "teste");

        assertThat(contar(atual)).isEqualTo(3);
        assertThat(contar(atual)).isEqualTo(3); // continua depois de fechar e abrir de novo
        assertThat(rec.resolve("revertido-teste.mv.db")).exists();
    }

    @Test
    void linhaDoUsuarioInternoNaoContaNaComparacao() {
        String a = "CREATE USER IF NOT EXISTS \"SA\" SALT 'aa' HASH 'bb' ADMIN;\nCREATE TABLE T(ID INT);";
        String b = "CREATE USER IF NOT EXISTS \"SA\" SALT 'cc' HASH 'dd' ADMIN;\nCREATE TABLE T(ID INT);";
        assertThat(GravacaoH2.semUsuario(a)).isEqualTo(GravacaoH2.semUsuario(b));
    }
}
