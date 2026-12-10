package br.com.projetoadv.config;

import com.zaxxer.hikari.HikariDataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.stereotype.Component;

import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Garante que o H2 grave as alteracoes no disco sozinho, a cada meio segundo.
 *
 * No H2 2.x o WRITE_DELAY fica guardado dentro do proprio banco, e o valor 0 DESLIGA a gravacao
 * automatica: tudo fica so na memoria ate o banco ser fechado normalmente. Se o sistema for encerrado
 * de repente (queda de energia, processo finalizado), perde-se tudo desde a abertura.
 *
 * Trocar o valor com o banco ja aberto NAO religa a gravacao (testado). Por isso o ajuste e feito ANTES
 * de o sistema abrir o banco: uma conexao propria grava WRITE_DELAY=500 e fecha o banco; quando o pool
 * de conexoes abre o banco em seguida, ele ja vem com a gravacao automatica ligada.
 */
@Component
public class GravacaoH2 implements BeanPostProcessor {

    /** Intervalo maximo (ms) entre uma alteracao e a gravacao dela no arquivo. */
    static final int ATRASO_MS = 500;

    private static final Logger log = LoggerFactory.getLogger(GravacaoH2.class);

    @Override
    public Object postProcessAfterInitialization(Object bean, String nome) {
        // O pool (Hikari) so abre o banco na primeira conexao pedida, entao aqui ele ainda esta fechado
        if (bean instanceof HikariDataSource ds && ds.getJdbcUrl() != null && ds.getJdbcUrl().startsWith("jdbc:h2:file:")) {
            ajustar(ds.getJdbcUrl(), ds.getUsername(), ds.getPassword());
        }
        return bean;
    }

    private void ajustar(String url, String usuario, String senha) {
        try {
            // Abre e fecha ate encontrar o valor certo ja gravado (normalmente 1 vez; 2 se estava desligada).
            // Testado: a primeira abertura depois de um fechamento com WRITE_DELAY=0 ainda perde dados,
            // mesmo trocando o valor; com mais um ciclo de abrir/fechar o banco fica normal.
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
