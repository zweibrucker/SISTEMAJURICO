package br.com.projetoadv.config;

import br.com.projetoadv.hospedagem.BancoDaUrl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Leva os dados para o banco PostgreSQL configurado no sistema (o "destino"), uma unica vez.
 * Roda com o sistema numa porta separada e termina sozinho:
 *
 *   java -jar escritorio.jar --server.port=8097 --jura.tribunais.cron=- [uma ou mais opcoes]
 *     --jura.copiar-do-h2=data/copia-para-nuvem   copia do banco H2 (caminho do .mv.db sem a extensao; use uma COPIA)
 *     --jura.copiar-de-postgres=true              copia de outro PostgreSQL, informado na variavel de ambiente
 *                                                 JURA_ORIGEM_DATABASE_URL (formato postgresql://... do Neon)
 *     --jura.importar-arquivos=data/arquivos      leva os arquivos da pasta para dentro do banco (tabela
 *                                                 arquivo_conteudo; so os que tem registro no sistema)
 *
 * Seguranca da copia de dados: so copia para um banco vazio, na mesma versao de estrutura, tudo numa transacao;
 * confere a quantidade de linhas de cada tabela e desfaz tudo se alguma nao bater. Tabela ou coluna antiga
 * (de antes do Flyway) e ignorada se estiver vazia; com dados, a copia para.
 */
@Component
@ConditionalOnExpression("'${jura.copiar-do-h2:}' != '' or '${jura.copiar-de-postgres:false}' == 'true' or '${jura.importar-arquivos:}' != ''")
public class CopiaParaNuvem implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(CopiaParaNuvem.class);

    /** Ordem de copia: uma tabela so depois das tabelas que ela referencia. */
    static final List<String> ORDEM = List.of(
            "usuario", "cliente", "processo", "tarefa", "sub_tarefa", "tarefa_participante", "tarefa_anexo",
            "tarefa_comentario", "evento", "atendimento", "anexo", "calculo", "contrato_honorarios", "lancamento",
            "documento", "feriado", "configuracao", "historico", "publicacao", "movimentacao", "redefinicao_senha",
            "arquivo_conteudo");

    private final DataSource destino;
    private final ApplicationContext contexto;
    private final String doH2;
    private final boolean dePostgres;
    private final String pastaArquivos;

    public CopiaParaNuvem(DataSource destino, ApplicationContext contexto,
                          @Value("${jura.copiar-do-h2:}") String doH2,
                          @Value("${jura.copiar-de-postgres:false}") boolean dePostgres,
                          @Value("${jura.importar-arquivos:}") String pastaArquivos) {
        this.destino = destino;
        this.contexto = contexto;
        this.doH2 = doH2;
        this.dePostgres = dePostgres;
        this.pastaArquivos = pastaArquivos;
    }

    @Override
    public void run(ApplicationArguments args) {
        int saida = 0;
        try (Connection pg = destino.getConnection()) {
            if (!doH2.isBlank() || dePostgres) {
                try (Connection origem = abrirOrigem()) {
                    log.info("COPIA CONCLUIDA. Linhas por tabela: {}", copiar(origem, pg));
                }
            }
            if (!pastaArquivos.isBlank()) {
                log.info("ARQUIVOS: {}", importarArquivos(Path.of(pastaArquivos), pg));
            }
        } catch (Exception e) {
            log.error("NAO CONCLUIDO (a copia de dados e desfeita por inteiro): {}", e.getMessage());
            saida = 1;
        }
        int codigo = saida;
        System.exit(SpringApplication.exit(contexto, () -> codigo));
    }

    private Connection abrirOrigem() throws SQLException {
        if (dePostgres) {
            String url = System.getenv("JURA_ORIGEM_DATABASE_URL");
            Map<String, Object> p = url == null ? null : BancoDaUrl.converter(url.trim());
            if (p == null) throw new SQLException("Defina JURA_ORIGEM_DATABASE_URL (postgresql://...) com o banco de origem.");
            return DriverManager.getConnection((String) p.get("spring.datasource.url"),
                    (String) p.get("spring.datasource.username"), (String) p.get("spring.datasource.password"));
        }
        // O H2 nao aceita caminho relativo sem "./": usa sempre o caminho completo
        String arquivo = Path.of(doH2).toAbsolutePath().normalize().toString().replace('\\', '/');
        if (!Files.exists(Path.of(arquivo + ".mv.db"))) throw new SQLException("Arquivo " + arquivo + ".mv.db nao encontrado.");
        return DriverManager.getConnection("jdbc:h2:file:" + arquivo + ";ACCESS_MODE_DATA=r", "sa", "");
    }

    // ------------------------------------------------------------------ copia de dados

    /** Copia tudo de origem (H2 ou PostgreSQL) para pg numa transacao. Devolve as linhas copiadas por tabela. */
    public static Map<String, Long> copiar(Connection origem, Connection pg) throws SQLException {
        if (h2(pg)) throw new SQLException("O destino precisa ser PostgreSQL. Ative o perfil nuvem.");
        conferirVersao(origem, pg);
        conferirTabelas(origem);

        pg.setAutoCommit(false);
        Map<String, Long> resultado = new LinkedHashMap<>();
        try {
            for (String tabela : ORDEM) {
                if (contar(pg, tabela) > 0) throw new SQLException("A tabela " + tabela + " no destino ja tem dados. A copia so e feita num banco vazio.");
            }
            for (String tabela : ORDEM) {
                if (!existe(origem, tabela)) { resultado.put(tabela, 0L); continue; }
                long copiadas = copiarTabela(origem, pg, tabela);
                ajustarSequencia(pg, tabela);
                long naOrigem = contar(origem, tabela);
                long noDestino = contar(pg, tabela);
                if (copiadas != naOrigem || noDestino != copiadas) {
                    throw new SQLException("Quantidade diferente na tabela " + tabela + ": origem " + naOrigem + ", destino " + noDestino);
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

    private static boolean h2(Connection c) throws SQLException {
        return c.getMetaData().getDatabaseProductName().equalsIgnoreCase("H2");
    }

    /** Nome da tabela/coluna como o banco guarda: maiusculo no H2, minusculo no PostgreSQL. */
    private static String nome(Connection c, String n) throws SQLException {
        return h2(c) ? n.toUpperCase() : n.toLowerCase();
    }

    private static String esquema(Connection c) throws SQLException {
        return h2(c) ? "PUBLIC" : c.getSchema();
    }

    private static boolean existe(Connection c, String tabela) throws SQLException {
        try (ResultSet r = c.getMetaData().getTables(null, esquema(c), nome(c, tabela), new String[]{"TABLE"})) {
            return r.next();
        }
    }

    private static void conferirVersao(Connection origem, Connection pg) throws SQLException {
        String vo = versao(origem);
        String vd = versao(pg);
        if (!Objects.equals(vo, vd)) {
            throw new SQLException("Versoes de estrutura diferentes: origem " + vo + ", destino " + vd
                    + ". Rode a mesma versao do sistema nos dois antes de copiar.");
        }
    }

    private static String versao(Connection c) throws SQLException {
        try (Statement s = c.createStatement();
             ResultSet r = s.executeQuery("select max(cast(\"version\" as integer)) from \"flyway_schema_history\" where \"success\" = true")) {
            return r.next() ? String.valueOf(r.getInt(1)) : null;
        }
    }

    /** Toda tabela da origem precisa estar na ORDEM (uma tabela nova esquecida aqui nao pode ficar para tras). */
    private static void conferirTabelas(Connection origem) throws SQLException {
        Set<String> faltando = new TreeSet<>();
        try (ResultSet r = origem.getMetaData().getTables(null, esquema(origem), "%", new String[]{"TABLE"})) {
            while (r.next()) {
                String t = r.getString("TABLE_NAME").toLowerCase();
                if (!t.equals("flyway_schema_history") && !ORDEM.contains(t)) faltando.add(t);
            }
        }
        // Tabela antiga e vazia (ex.: "comentario", de antes do Flyway) nao tem o que copiar
        for (Iterator<String> i = faltando.iterator(); i.hasNext(); ) {
            String t = i.next();
            if (contar(origem, t) == 0) {
                log.info("Tabela antiga e vazia ignorada: {}", t);
                i.remove();
            }
        }
        if (!faltando.isEmpty()) throw new SQLException("Tabelas sem ordem de copia definida: " + faltando);
    }

    private static long copiarTabela(Connection origem, Connection pg, String tabela) throws SQLException {
        List<String> colunas = new ArrayList<>();
        try (ResultSet r = origem.getMetaData().getColumns(null, esquema(origem), nome(origem, tabela), "%")) {
            while (r.next()) colunas.add(r.getString("COLUMN_NAME").toLowerCase());
        }
        // Colunas antigas que o sistema nao usa mais (de antes do Flyway): vazias sao ignoradas;
        // com dados, a copia para, para nada se perder sem aviso
        Set<String> noDestino = new HashSet<>();
        try (ResultSet r = pg.getMetaData().getColumns(null, esquema(pg), tabela, "%")) {
            while (r.next()) noDestino.add(r.getString("COLUMN_NAME").toLowerCase());
        }
        for (Iterator<String> i = colunas.iterator(); i.hasNext(); ) {
            String c = i.next();
            if (noDestino.contains(c)) continue;
            try (Statement s = origem.createStatement();
                 ResultSet r = s.executeQuery("select count(*) from \"" + nome(origem, tabela) + "\" where \"" + nome(origem, c) + "\" is not null")) {
                r.next();
                if (r.getLong(1) > 0) {
                    throw new SQLException("A coluna antiga " + tabela + "." + c + " tem " + r.getLong(1)
                            + " valor(es) e nao existe mais no sistema. Copia interrompida para nada se perder.");
                }
            }
            log.info("Coluna antiga e vazia ignorada: {}.{}", tabela, c);
            i.remove();
        }

        List<String> naOrigem = new ArrayList<>();
        for (String c : colunas) naOrigem.add("\"" + nome(origem, c) + "\"");
        String lista = String.join(", ", colunas.stream().map(c -> "\"" + c + "\"").toList());
        String marcas = String.join(", ", Collections.nCopies(colunas.size(), "?"));
        long n = 0;
        try (Statement s = origem.createStatement();
             ResultSet r = s.executeQuery("select " + String.join(", ", naOrigem) + " from \"" + nome(origem, tabela) + "\"");
             PreparedStatement p = pg.prepareStatement("insert into \"" + tabela + "\" (" + lista + ") values (" + marcas + ")")) {
            while (r.next()) {
                for (int i = 1; i <= colunas.size(); i++) p.setObject(i, valor(r.getObject(i)));
                p.addBatch();
                if (++n % 200 == 0) p.executeBatch();
            }
            p.executeBatch();
        }
        return n;
    }

    /** Valores que o PostgreSQL nao recebe direto (ENUM e BLOB do H2) viram texto ou bytes. */
    private static Object valor(Object v) throws SQLException {
        if (v instanceof Blob b) return b.getBytes(1, (int) b.length());
        if (v instanceof Clob c) return c.getSubString(1, (int) c.length());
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
        try (Statement s = c.createStatement();
             ResultSet r = s.executeQuery("select count(*) from \"" + nome(c, tabela) + "\"")) {
            r.next();
            return r.getLong(1);
        }
    }

    // ------------------------------------------------------------------ arquivos

    /**
     * Leva para a tabela arquivo_conteudo cada arquivo da pasta que tem registro no sistema
     * (anexos de clientes e tarefas e documentos da biblioteca, inclusive a versao anterior).
     * Os que ja estao no banco ficam como estao. Devolve um resumo.
     */
    public static Map<String, Integer> importarArquivos(Path pasta, Connection pg) throws SQLException, IOException {
        if (!Files.isDirectory(pasta)) throw new IOException("Pasta " + pasta.toAbsolutePath() + " nao encontrada.");
        Set<String> registrados = new HashSet<>();
        Set<String> noBanco = new HashSet<>();
        try (Statement s = pg.createStatement()) {
            for (String sql : List.of("select nome_armazenado from anexo", "select nome_armazenado from tarefa_anexo",
                    "select nome_armazenado from documento", "select anterior_nome_armazenado from documento where anterior_nome_armazenado is not null")) {
                try (ResultSet r = s.executeQuery(sql)) { while (r.next()) registrados.add(r.getString(1)); }
            }
            try (ResultSet r = s.executeQuery("select nome_armazenado from arquivo_conteudo")) { while (r.next()) noBanco.add(r.getString(1)); }
        }
        int levados = 0, jaEstavam = 0, semRegistro = 0;
        List<Path> arquivos;
        try (var lista = Files.list(pasta)) { arquivos = lista.filter(Files::isRegularFile).toList(); }
        try (PreparedStatement p = pg.prepareStatement(
                "insert into arquivo_conteudo (nome_armazenado, conteudo, tamanho, criado_em) values (?, ?, ?, ?)")) {
            for (Path a : arquivos) {
                String nome = a.getFileName().toString();
                if (!registrados.contains(nome)) { semRegistro++; continue; }
                if (noBanco.contains(nome)) { jaEstavam++; continue; }
                byte[] conteudo = Files.readAllBytes(a);
                p.setString(1, nome);
                p.setBytes(2, conteudo);
                p.setLong(3, conteudo.length);
                p.setObject(4, LocalDateTime.now());
                p.executeUpdate();
                levados++;
            }
        }
        Set<String> naPasta = new HashSet<>();
        arquivos.forEach(a -> naPasta.add(a.getFileName().toString()));
        long faltando = registrados.stream().filter(n -> !naPasta.contains(n) && !noBanco.contains(n)).count();
        Map<String, Integer> resumo = new LinkedHashMap<>();
        resumo.put("levados", levados);
        resumo.put("ja_estavam", jaEstavam);
        resumo.put("sem_registro_ignorados", semRegistro);
        resumo.put("registrados_sem_arquivo", (int) faltando);
        return resumo;
    }
}
