package br.com.projetoadv.hospedagem;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Hospedagem: aceita o banco na forma que o painel do Neon mostra (variavel DATABASE_URL,
 * "postgresql://usuario:senha@servidor/banco?sslmode=require") e a converte para o formato do Java
 * (spring.datasource.url, username e password). Assim, no painel da hospedagem basta colar um valor.
 * Usa a conexao direta (sem "-pooler"), que o controle de versao da estrutura (Flyway) exige.
 * Fica abaixo das variaveis de ambiente e da linha de comando: um spring.datasource.url explicito vale mais.
 */
public class BancoDaUrl implements EnvironmentPostProcessor {

    private static final Pattern URL = Pattern.compile(
            "postgres(?:ql)?://(?<usuario>[^:@/\\s'\"]+):(?<senha>[^@/\\s'\"]+)@(?<servidor>[^/:?\\s'\"]+)(?::(?<porta>\\d+))?/(?<banco>[^?\\s'\"]+)");

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment ambiente, SpringApplication aplicacao) {
        String valor = ambiente.getProperty("DATABASE_URL");
        if (valor == null || valor.isBlank()) return;
        Map<String, Object> props = converter(valor.trim());
        if (props == null) {
            // Para aqui com uma mensagem clara (sem mostrar o valor, que tem a senha)
            throw new IllegalStateException("DATABASE_URL nao reconhecido (" + valor.trim().length() + " caracteres). Use o "
                    + "\"Connection string\" do painel do Neon, no formato postgresql://usuario:senha@servidor/banco?sslmode=require");
        }
        var fonte = new MapPropertySource("jura-database-url", props);
        if (ambiente.getPropertySources().contains(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME)) {
            ambiente.getPropertySources().addAfter(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, fonte);
        } else {
            ambiente.getPropertySources().addLast(fonte);
        }
    }

    /**
     * null se nao houver uma URL postgresql:// reconhecida. Aceita tambem o valor com aspas, espacos ou o
     * comando inteiro copiado do painel (psql 'postgresql://...').
     */
    public static Map<String, Object> converter(String url) {
        var m = URL.matcher(url);
        if (!m.find()) return null;
        String servidor = m.group("servidor").replaceFirst("-pooler(?=\\.)", "");
        String porta = m.group("porta") == null ? "5432" : m.group("porta");
        return Map.of(
                "spring.datasource.url", "jdbc:postgresql://" + servidor + ":" + porta + "/" + m.group("banco") + "?sslmode=require",
                "spring.datasource.username", URLDecoder.decode(m.group("usuario"), StandardCharsets.UTF_8),
                "spring.datasource.password", URLDecoder.decode(m.group("senha"), StandardCharsets.UTF_8));
    }
}
