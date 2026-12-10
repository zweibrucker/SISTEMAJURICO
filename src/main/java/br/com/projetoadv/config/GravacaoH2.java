package br.com.projetoadv.config;

import com.zaxxer.hikari.HikariDataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.stream.Collectors;

/**
 * Protege o banco H2 em arquivo antes de o sistema abri-lo. Faz duas coisas, nesta ordem:
 *
 * 1) PROTECAO CONTRA REVERSAO (defeito do H2 2.5 testado com o banco real em 2026-12-09):
 *    depois que o sistema e encerrado a forca (processo finalizado, queda de energia), o arquivo pode
 *    ficar num estado em que a primeira abertura enxerga os dados mais novos, mas ao fechar descarta tudo
 *    e volta para uma versao antiga (inclusive o que a propria sessao gravou). Por isso, a cada inicio:
 *    - guarda uma copia bruta do arquivo em data/recuperacao/antes-da-abertura.mv.db;
 *    - exporta o conteudo (SCRIPT) na primeira abertura e de novo numa segunda abertura;
 *    - se as duas exportacoes diferirem, o banco foi revertido: ele e reconstruido a partir da primeira
 *      exportacao (a que tinha os dados mais novos). O arquivo revertido e o original ficam guardados.
 *
 * 2) GRAVACAO AUTOMATICA: no H2 2.x o WRITE_DELAY fica guardado dentro do proprio banco, e o valor 0
 *    DESLIGA a gravacao automatica (tudo fica so na memoria ate o banco ser fechado normalmente).
 *    Trocar o valor com o banco ja aberto nao religa a gravacao; por isso uma conexao propria grava
 *    WRITE_DELAY=500 e fecha o banco antes de o pool de conexoes abri-lo.
 */
@Component
public class GravacaoH2 implements BeanPostProcessor {

    /** Intervalo maximo (ms) entre uma alteracao e a gravacao dela no arquivo. */
    static final int ATRASO_MS = 500;

    private static final Logger log = LoggerFactory.getLogger(GravacaoH2.class);
    private static final DateTimeFormatter CARIMBO = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss");

    @Override
    public Object postProcessAfterInitialization(Object bean, String nome) {
        // O pool (Hikari) so abre o banco na primeira conexao pedida, entao aqui ele ainda esta fechado
        if (bean instanceof HikariDataSource ds && ds.getJdbcUrl() != null && ds.getJdbcUrl().startsWith("jdbc:h2:file:")) {
            proteger(ds.getJdbcUrl(), ds.getUsername(), ds.getPassword());
            ajustar(ds.getJdbcUrl(), ds.getUsername(), ds.getPassword());
        }
        return bean;
    }

    // ------------------------------------------------------------------ 1) reversao

    /** Arquivo .mv.db do banco a partir da URL (jdbc:h2:file:./data/escritorio;OPCOES). */
    static Path arquivo(String url) {
        String base = url.substring("jdbc:h2:file:".length());
        int opcoes = base.indexOf(';');
        if (opcoes >= 0) base = base.substring(0, opcoes);
        return Path.of(base + ".mv.db").toAbsolutePath().normalize();
    }

    /** Resultado da verificacao (usado nos testes). */
    enum Situacao { NOVO, INTACTO, RECONSTRUIDO, FALHOU }

    Situacao proteger(String url, String usuario, String senha) {
        Path arquivo = arquivo(url);
        if (!Files.exists(arquivo)) return Situacao.NOVO;
        Path pasta = arquivo.getParent().resolve("recuperacao");
        Path primeira = pasta.resolve("exportacao-1.sql");
        Path segunda = pasta.resolve("exportacao-2.sql");
        try {
            Files.createDirectories(pasta);
            Files.copy(arquivo, pasta.resolve("antes-da-abertura.mv.db"), StandardCopyOption.REPLACE_EXISTING);

            String s1 = exportar(url, usuario, senha, primeira);
            String s2 = exportar(url, usuario, senha, segunda);
            if (semUsuario(s1).equals(semUsuario(s2))) {
                Files.deleteIfExists(primeira);
                Files.deleteIfExists(segunda);
                return Situacao.INTACTO;
            }

            String carimbo = LocalDateTime.now().format(CARIMBO);
            log.warn("H2: o banco voltou para uma versão antiga ao ser aberto (efeito de um encerramento à força). "
                    + "Reconstruindo a partir da leitura com os dados mais novos...");
            reconstruir(arquivo, primeira, usuario, senha, pasta, carimbo);
            Files.move(segunda, pasta.resolve("exportacao-revertida-" + carimbo + ".sql"), StandardCopyOption.REPLACE_EXISTING);
            Files.move(primeira, pasta.resolve("exportacao-usada-" + carimbo + ".sql"), StandardCopyOption.REPLACE_EXISTING);
            log.warn("H2: banco reconstruído com os dados mais novos. Cópias do arquivo anterior em {}", pasta);
            return Situacao.RECONSTRUIDO;
        } catch (SQLException | IOException e) {
            log.error("H2: não foi possível verificar o banco antes de abrir ({}). "
                    + "A cópia bruta de antes da abertura está em {}", e.getMessage(), pasta);
            return Situacao.FALHOU;
        }
    }

    /**
     * Cria um banco novo a partir da exportacao e o coloca no lugar do atual.
     * O arquivo atual (revertido) e a copia bruta de antes da abertura ficam guardados na pasta de recuperacao.
     */
    static void reconstruir(Path arquivo, Path exportacao, String usuario, String senha, Path pasta, String carimbo)
            throws SQLException, IOException {
        String nomeNovo = "reconstruido-" + carimbo;
        Path novo = pasta.resolve(nomeNovo + ".mv.db");
        try (var con = DriverManager.getConnection("jdbc:h2:file:" + pasta.resolve(nomeNovo).toString().replace('\\', '/'), usuario, senha);
             var st = con.createStatement()) {
            st.execute("RUNSCRIPT FROM '" + exportacao.toString().replace("'", "''") + "'");
        }
        Path original = pasta.resolve("antes-da-abertura.mv.db");
        if (Files.exists(original)) Files.copy(original, pasta.resolve("original-" + carimbo + ".mv.db"), StandardCopyOption.REPLACE_EXISTING);
        Files.move(arquivo, pasta.resolve("revertido-" + carimbo + ".mv.db"), StandardCopyOption.REPLACE_EXISTING);
        Files.move(novo, arquivo);
    }

    private static String exportar(String url, String usuario, String senha, Path destino) throws SQLException, IOException {
        try (var con = DriverManager.getConnection(url, usuario, senha); var st = con.createStatement()) {
            st.execute("SCRIPT TO '" + destino.toString().replace("'", "''") + "'");
        }
        return Files.readString(destino);
    }

    /** A linha do usuario interno do H2 muda a cada exportacao (senha cifrada com sal novo): nao conta. */
    static String semUsuario(String script) {
        return script.lines().filter(l -> !l.startsWith("CREATE USER ")).collect(Collectors.joining("\n"));
    }

    // ------------------------------------------------------------------ 2) gravacao automatica

    private void ajustar(String url, String usuario, String senha) {
        try {
            // Abre e fecha ate encontrar o valor certo ja gravado (normalmente 1 vez; 2 se estava desligada).
            for (int tentativa = 1; tentativa <= 3; tentativa++) {
                try (var con = DriverManager.getConnection(url, usuario, senha); var st = con.createStatement()) {
                    int atual = valorAtual(st);
                    if (atual == ATRASO_MS) {
                        log.info("H2: gravacao automatica no disco a cada {} ms", ATRASO_MS);
                        return;
                    }
                    st.execute("SET WRITE_DELAY " + ATRASO_MS);
                    st.execute("CHECKPOINT SYNC");
                    log.warn("H2: gravacao automatica estava desligada (WRITE_DELAY={}); religando", atual);
                } // fechar a unica conexao fecha o banco e grava a configuracao
            }
            log.error("H2: nao foi possivel confirmar a gravacao automatica (WRITE_DELAY)");
        } catch (SQLException e) {
            log.error("H2: nao foi possivel conferir a gravacao automatica: {}", e.getMessage());
        }
    }

    private static int valorAtual(java.sql.Statement st) throws SQLException {
        int atual = ATRASO_MS;
        try (var rs = st.executeQuery("SELECT SETTING_VALUE FROM INFORMATION_SCHEMA.SETTINGS WHERE SETTING_NAME = 'WRITE_DELAY'")) {
            while (rs.next()) atual = Math.min(atual, Integer.parseInt(rs.getString(1).trim()));
        } catch (NumberFormatException e) {
            return 0;
        }
        return atual;
    }
}
