package br.com.projetoadv.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.*;
import java.util.*;

/**
 * Copia, uma unica vez, todos os dados do banco H2 (computador) para o PostgreSQL da nuvem.
 *
 * Uso (com o sistema parado e o banco da nuvem ja configurado pelo configurar-banco.ps1):
 *   java -jar escritorio.jar --server.port=8097
 *        --jura.tribunais.cron=- --jura.copiar-do-h2=data/copia-para-nuvem
 * (o caminho e o do arquivo .mv.db sem a extensao; use uma COPIA do banco, nunca o original).
 *
 * Seguranca: so copia para um banco vazio, na mesma versao de estrutura, tudo numa transacao;
 * confere a quantidade de linhas de cada tabela e desfaz tudo se alguma nao bater.
 */
@Component
@ConditionalOnProperty("jura.copiar-do-h2")
public class CopiaH2ParaPostgres implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(CopiaH2ParaPostgres.class);

    /** Ordem de copia: uma tabela so depois das tabelas que ela referencia. */
    static final List<String> ORDEM = List.of(
            "usuario", "cliente", "processo", "tarefa", "sub_tarefa", "tarefa_participante", "tarefa_anexo",
            "tarefa_comentario", "evento", "atendimento", "anexo", "calculo", "contrato_honorarios", "lancamento",
            "documento", "feriado", "configuracao", "historico", "publicacao", "movimentacao", "redefinicao_senha");

    private final DataSource destino;
    private final ApplicationContext contexto;
    private final String origem;

    public CopiaH2ParaPostgres(DataSource destino, ApplicationContext contexto, @Value("${jura.copiar-do-h2}") String origem) {
        this.destino = destino;
        this.contexto = contexto;
        this.origem = origem;
    }

    @Override
    public void run(ApplicationArguments args) {
        int saida = 0;
        // O H2 nao aceita caminho relativo sem "./": usa sempre o caminho completo
        String arquivo = java.nio.file.Path.of(origem).toAbsolutePath().normalize().toString().replace('\\', '/');
        if (!java.nio.file.Files.exists(java.nio.file.Path.of(arquivo + ".mv.db"))) {
            log.error("COPIA NAO FEITA: arquivo {}.mv.db nao encontrado", arquivo);
            System.exit(SpringApplication.exit(contexto, () -> 1));
            return;
        }
        String url = "jdbc:h2:file:" + arquivo + ";ACCESS_MODE_DATA=r";
        try (Connection h2 = DriverManager.getConnection(url, "sa", "");
             Connection pg = destino.getConnection()) {
            Map<String, Long> linhas = copiar(h2, pg);
            log.info("COPIA CONCLUIDA. Linhas por tabela: {}", linhas);
        } catch (Exception e) {
            log.error("COPIA NAO FEITA (nada foi gravado na nuvem): {}", e.getMessage());
            saida = 1;
        }
        int codigo = saida;
        System.exit(SpringApplication.exit(contexto, () -> codigo));
    }

    /** Copia tudo de h2 para pg numa transacao. Devolve as linhas copiadas por tabela. */
    public static Map<String, Long> copiar(Connection h2, Connection pg) throws SQLException {
        if (!pg.getMetaData().getDatabaseProductName().toLowerCase().contains("postgres")) {
            throw new SQLException("O destino nao e PostgreSQL. Ative o perfil nuvem.");
        }
        conferirVersao(h2, pg);
        conferirTabelas(h2);

        pg.setAutoCommit(false);
        Map<String, Long> resultado = new LinkedHashMap<>();
        try {
            for (String tabela : ORDEM) {
                if (contar(pg, tabela) > 0) throw new SQLException("A tabela " + tabela + " na nuvem ja tem dados. A copia so e feita num banco vazio.");
            }
            for (String tabela : ORDEM) {
                long copiadas = copiarTabela(h2, pg, tabela);
                ajustarSequencia(pg, tabela);
                long noDestino = contar(pg, tabela);
                if (copiadas != contar(h2, tabela) || noDestino != copiadas) {
                    throw new SQLException("Quantidade diferente na tabela " + tabela + ": origem " + contar(h2, tabela)
                            + ", nuvem " + noDestino);
                }
                resultado.put(tabela, copiadas);
            }
            pg.commit();
            return resultado;
        } catch (SQLException | RuntimeException e) {
            pg.rollback();
            throw e;
        } finally {
            pg.setAutoCommit(true);
        }
    }

    private static void conferirVersao(Connection h2, Connection pg) throws SQLException {
        String vh2 = versao(h2, "\"flyway_schema_history\"");
        String vpg = versao(pg, "flyway_schema_history");
        if (!Objects.equals(vh2, vpg)) {
            throw new SQLException("Versoes de estrutura diferentes: H2 " + vh2 + ", nuvem " + vpg
                    + ". Rode a mesma versao do sistema nos dois antes de copiar.");
        }
    }

    private static String versao(Connection c, String tabela) throws SQLException {
        try (Statement s = c.createStatement();
             ResultSet r = s.executeQuery("select max(cast(\"version\" as integer)) from " + tabela + " where \"success\" = true")) {
            return r.next() ? String.valueOf(r.getInt(1)) : null;
        }
    }

    /** Toda tabela do H2 precisa estar na ORDEM (uma tabela nova esquecida aqui nao pode ficar para tras). */
    private static void conferirTabelas(Connection h2) throws SQLException {
        Set<String> faltando = new TreeSet<>();
        try (ResultSet r = h2.getMetaData().getTables(null, "PUBLIC", "%", new String[]{"TABLE"})) {
            while (r.next()) {
                String t = r.getString("TABLE_NAME").toLowerCase();
                if (!t.equals("flyway_schema_history") && !ORDEM.contains(t)) faltando.add(t);
            }
        }
        // Tabela antiga e vazia (ex.: "comentario", de antes do Flyway) nao tem o que copiar
        for (Iterator<String> i = faltando.iterator(); i.hasNext(); ) {
            String t = i.next();
            if (contar(h2, t) == 0) {
                log.info("Tabela antiga e vazia ignorada: {}", t);
                i.remove();
            }
        }
        if (!faltando.isEmpty()) throw new SQLException("Tabelas sem ordem de copia definida: " + faltando);
    }

    private static long copiarTabela(Connection h2, Connection pg, String tabela) throws SQLException {
        List<String> colunas = new ArrayList<>();
        try (ResultSet r = h2.getMetaData().getColumns(null, "PUBLIC", tabela.toUpperCase(), "%")) {
            while (r.next()) colunas.add(r.getString("COLUMN_NAME").toLowerCase());
        }
        // Colunas antigas que o sistema nao usa mais (de antes do Flyway): vazias sao ignoradas;
        // com dados, a copia para, para nada se perder sem aviso
        Set<String> noDestino = new HashSet<>();
        try (PreparedStatement p = pg.prepareStatement(
                "select column_name from information_schema.columns where table_schema = current_schema() and table_name = ?")) {
            p.setString(1, tabela);
            try (ResultSet r = p.executeQuery()) { while (r.next()) noDestino.add(r.getString(1)); }
        }
        for (Iterator<String> i = colunas.iterator(); i.hasNext(); ) {
            String c = i.next();
            if (noDestino.contains(c)) continue;
            try (Statement s = h2.createStatement();
                 ResultSet r = s.executeQuery("select count(*) from \"" + tabela.toUpperCase() + "\" where \"" + c.toUpperCase() + "\" is not null")) {
                r.next();
                if (r.getLong(1) > 0) {
                    throw new SQLException("A coluna antiga " + tabela + "." + c + " tem " + r.getLong(1)
                            + " valor(es) e nao existe mais no sistema. Copia interrompida para nada se perder.");
                }
            }
            log.info("Coluna antiga e vazia ignorada: {}.{}", tabela, c);
            i.remove();
        }
        String lista = String.join(", ", colunas.stream().map(c -> "\"" + c + "\"").toList());
        String marcas = String.join(", ", Collections.nCopies(colunas.size(), "?"));
        String insert = "insert into \"" + tabela + "\" (" + lista + ") values (" + marcas + ")";
        long n = 0;
        try (Statement s = h2.createStatement();
             ResultSet r = s.executeQuery("select " + lista.toUpperCase() + " from \"" + tabela.toUpperCase() + "\"");
             PreparedStatement p = pg.prepareStatement(insert)) {
            while (r.next()) {
                for (int i = 1; i <= colunas.size(); i++) p.setObject(i, valor(r.getObject(i)));
                p.addBatch();
                if (++n % 500 == 0) p.executeBatch();
            }
            p.executeBatch();
        }
        return n;
    }

    /** Valores do H2 que o PostgreSQL nao conhece (ex.: ENUM) seguem como texto. */
    private static Object valor(Object v) {
        if (v == null || v instanceof String || v instanceof Number || v instanceof Boolean
                || v instanceof java.util.Date || v instanceof java.time.temporal.Temporal || v instanceof byte[]) return v;
        return v.toString();
    }

    /** Depois de copiar com os mesmos ids, o proximo id novo precisa vir depois do maior copiado. */
    private static void ajustarSequencia(Connection pg, String tabela) throws SQLException {
        String seq;
        // So tabelas com coluna id (consultar sem ela daria erro, e um erro anula a transacao inteira no PostgreSQL)
        try (PreparedStatement p = pg.prepareStatement("""
                select pg_get_serial_sequence(table_name, 'id') from information_schema.columns
                where table_schema = current_schema() and table_name = ? and column_name = 'id'""")) {
            p.setString(1, tabela);
            try (ResultSet r = p.executeQuery()) { seq = r.next() ? r.getString(1) : null; }
        }
        if (seq == null) return;
        try (Statement s = pg.createStatement()) {
            s.execute("select setval('" + seq + "', coalesce((select max(id) from \"" + tabela + "\"), 0) + 1, false)");
        }
    }

    private static long contar(Connection c, String tabela) throws SQLException {
        boolean h2 = c.getMetaData().getDatabaseProductName().equalsIgnoreCase("H2");
        try (Statement s = c.createStatement();
             ResultSet r = s.executeQuery("select count(*) from \"" + (h2 ? tabela.toUpperCase() : tabela) + "\"")) {
            r.next();
            return r.getLong(1);
        }
    }
}
