package br.com.projetoadv.hospedagem;

import br.com.projetoadv.TesteApi;
import br.com.projetoadv.biblioteca.BibliotecaApiTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Pecas da hospedagem: arquivos no banco, /api/saude, DATABASE_URL e o freio de tentativas de login. */
@TestPropertySource(properties = "jura.arquivos.no-banco=true")
class HospedagemTest extends TesteApi {

    private static final String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";

    @Autowired JdbcTemplate jdbc;

    @Test
    void arquivosFicamNoBancoQuandoNaoHaDisco() throws Exception {
        long cliente = novoCliente("Cliente Arquivo no Banco");
        byte[] conteudo = BibliotecaApiTest.docx("Contratante: {{cliente_nome}}.");
        var arquivo = new MockMultipartFile("arquivo", "Contrato.docx", DOCX, conteudo);
        long doc = id(como(GESTORA, MockMvcRequestBuilders.multipart("/api/biblioteca").file(arquivo).param("categoria", "CONTRATO"))
                .andExpect(status().isOk()), "$.id");
        String nome = jdbc.queryForObject("select nome_armazenado from documento where id = ?", String.class, doc);
        assertEquals(1, jdbc.queryForObject("select count(*) from arquivo_conteudo where nome_armazenado = ?", Integer.class, nome));

        byte[] baixado = como(GESTORA, get("/api/biblioteca/" + doc + "/arquivo?baixar=true"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assertArrayEquals(conteudo, baixado);

        byte[] gerado = como(GESTORA, post("/api/biblioteca/" + doc + "/gerar", "{\"clienteId\":" + cliente + "}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assertTrue(BibliotecaApiTest.documentoXml(gerado).contains("Contratante: Cliente Arquivo no Banco."));

        como(GESTORA, delete("/api/biblioteca/" + doc)).andExpect(status().isNoContent());
        assertEquals(0, jdbc.queryForObject("select count(*) from arquivo_conteudo where nome_armazenado = ?", Integer.class, nome));
    }

    @Test
    void saudeEPublicaENaoPedeLogin() throws Exception {
        mvc.perform(get("/api/saude")).andExpect(status().isOk()).andExpect(jsonPath("$.situacao").value("ok"));
    }

    @Test
    void databaseUrlDoNeonViraConfiguracaoDoJava() {
        Map<String, Object> p = BancoDaUrl.converter(
                "postgresql://neondb_owner:s%40nha@ep-abc-123-pooler.us-east-1.aws.neon.tech/neondb?sslmode=require&channel_binding=require");
        assertNotNull(p);
        assertEquals("jdbc:postgresql://ep-abc-123.us-east-1.aws.neon.tech:5432/neondb?sslmode=require", p.get("spring.datasource.url"));
        assertEquals("neondb_owner", p.get("spring.datasource.username"));
        assertEquals("s@nha", p.get("spring.datasource.password"));
        assertNull(BancoDaUrl.converter("jdbc:h2:mem:x"));

        // Copiado com o comando do painel, entre aspas ou com espacos
        for (String colado : new String[]{
                "psql 'postgresql://u:p@ep-x-1.us-east-1.aws.neon.tech/neondb?sslmode=require&channel_binding=require'",
                "\"postgresql://u:p@ep-x-1.us-east-1.aws.neon.tech/neondb?sslmode=require\"",
                "  postgresql://u:p@ep-x-1.us-east-1.aws.neon.tech/neondb\n"}) {
            var q = BancoDaUrl.converter(colado);
            assertNotNull(q, colado);
            assertEquals("jdbc:postgresql://ep-x-1.us-east-1.aws.neon.tech:5432/neondb?sslmode=require", q.get("spring.datasource.url"));
            assertEquals("p", q.get("spring.datasource.password"));
        }
    }

    @Test
    void leitorDoDatabaseUrlERegistradoEValeMaisQueOsArquivosDeConfiguracao() {
        // Registrado em META-INF/spring.factories (senao o Spring nem o chama na partida)
        String fabricas;
        try (var in = getClass().getClassLoader().getResourceAsStream("META-INF/spring.factories")) {
            fabricas = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
        assertTrue(fabricas.contains("org.springframework.boot.EnvironmentPostProcessor=br.com.projetoadv.hospedagem.BancoDaUrl"), fabricas);

        var ambiente = new org.springframework.core.env.StandardEnvironment();
        ambiente.getPropertySources().addLast(new org.springframework.core.env.MapPropertySource("arquivo",
                Map.of("spring.datasource.url", "${JURA_BANCO_URL}")));
        ambiente.getPropertySources().addFirst(new org.springframework.core.env.MapPropertySource("painel",
                Map.of("DATABASE_URL", "psql 'postgresql://u:p@ep-x-1.us-east-1.aws.neon.tech/neondb?sslmode=require'")));
        new BancoDaUrl().postProcessEnvironment(ambiente, null);
        assertEquals("jdbc:postgresql://ep-x-1.us-east-1.aws.neon.tech:5432/neondb?sslmode=require",
                ambiente.getProperty("spring.datasource.url"));

        // Na hospedagem (perfil render) sem DATABASE_URL: para com o aviso do que falta
        var semBanco = new org.springframework.core.env.StandardEnvironment();
        semBanco.setActiveProfiles("render");
        // Sem as variaveis deste computador (aqui pode existir JURA_BANCO_URL de verdade)
        semBanco.getPropertySources().remove(org.springframework.core.env.StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        semBanco.getPropertySources().remove(org.springframework.core.env.StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        var falta = assertThrows(IllegalStateException.class, () -> new BancoDaUrl().postProcessEnvironment(semBanco, null));
        assertTrue(falta.getMessage().contains("DATABASE_URL"), falta.getMessage());

        var errado = new org.springframework.core.env.StandardEnvironment();
        errado.getPropertySources().addFirst(new org.springframework.core.env.MapPropertySource("painel",
                Map.of("DATABASE_URL", "neondb_owner:XyZ987segredo")));
        var e = assertThrows(IllegalStateException.class, () -> new BancoDaUrl().postProcessEnvironment(errado, null));
        assertFalse(e.getMessage().contains("XyZ987segredo"), "a mensagem nao pode mostrar o valor");
    }

    @Test
    void cincoSenhasErradasBloqueiamOLoginPor15Minutos() throws Exception {
        for (int i = 0; i < 5; i++) {
            mvc.perform(MockMvcRequestBuilders.post("/api/auth/login").with(csrf()).param("email", COLABORADORA).param("senha", "errada"))
                    .andExpect(status().isUnauthorized());
        }
        // Mesmo com a senha certa, fica bloqueado
        mvc.perform(MockMvcRequestBuilders.post("/api/auth/login").with(csrf()).param("email", COLABORADORA).param("senha", "x"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.erro").value(containsString("Aguarde 15 minutos")));
        // Outra pessoa continua entrando normalmente
        mvc.perform(MockMvcRequestBuilders.post("/api/auth/login").with(csrf()).param("email", GESTORA).param("senha", "x"))
                .andExpect(status().isOk());
    }
}
