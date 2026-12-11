package br.com.projetoadv;

import br.com.projetoadv.model.Usuario;
import br.com.projetoadv.repository.UsuarioRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

/**
 * Base dos testes da API: sobe o sistema inteiro com banco em memoria (src/test/resources/config)
 * e cria duas pessoas: uma gestora e uma colaboradora comum.
 * Uso: {@code como(GESTORA, get("/api/feriados")).andExpect(status().isOk());}
 * O envio de e-mail fica desligado mesmo com SPRING_MAIL_* configurado no Windows
 * (variaveis de ambiente valem mais que o application.properties dos testes): nenhum teste manda e-mail de verdade.
 * Pelo mesmo motivo o banco e fixado aqui: mesmo com o banco da nuvem configurado no Windows
 * (JURA_PERFIL=nuvem, JURA_BANCO_*), os testes nunca o usam.
 * Com -Dbanco=postgres, os testes rodam num PostgreSQL temporario (PostgresDeTeste).
 */
@SpringBootTest(properties = {
        "spring.autoconfigure.exclude=org.springframework.boot.mail.autoconfigure.MailSenderAutoConfiguration",
        "spring.profiles.active=teste",
        "spring.datasource.url=jdbc:h2:mem:jura-teste;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password="})
@AutoConfigureMockMvc
public abstract class TesteApi {

    @org.springframework.test.context.DynamicPropertySource
    static void banco(org.springframework.test.context.DynamicPropertyRegistry r) {
        if (PostgresDeTeste.ativo()) {
            r.add("spring.datasource.url", PostgresDeTeste::url);
            r.add("spring.datasource.username", () -> "postgres");
            r.add("spring.datasource.password", () -> "");
        }
    }

    protected static final String GESTORA = "gestora@teste.local";
    protected static final String COLABORADORA = "colaboradora@teste.local";

    @Autowired protected MockMvc mvc;
    @Autowired protected UsuarioRepository usuarios;
    @Autowired private UserDetailsService detalhes;

    @org.junit.jupiter.api.BeforeEach
    void criarPessoas() {
        if (usuarios.findByEmail(GESTORA).isEmpty()) {
            var g = new Usuario("Gestora Teste", GESTORA, "{noop}x", Usuario.Perfil.ADVOGADO);
            g.setAtivo(true);
            g.setGestor(true);
            usuarios.save(g);
            var c = new Usuario("Colaboradora Teste", COLABORADORA, "{noop}x", Usuario.Perfil.ADMIN);
            c.setAtivo(true);
            usuarios.save(c);
        }
    }

    /** Executa a requisicao logado como a pessoa (com token CSRF). */
    protected ResultActions como(String email, AbstractMockHttpServletRequestBuilder<?> req) throws Exception {
        return mvc.perform(req.with(user(detalhes.loadUserByUsername(email))).with(csrf()));
    }

    /** Valor de um campo do JSON da resposta (ex.: "$.id"). */
    protected static <T> T campo(ResultActions r, String caminho) throws Exception {
        return com.jayway.jsonpath.JsonPath.read(r.andReturn().getResponse().getContentAsString(), caminho);
    }

    protected static long id(ResultActions r, String caminho) throws Exception {
        return ((Number) campo(r, caminho)).longValue();
    }

    protected long idUsuario(String email) {
        return usuarios.findByEmail(email).orElseThrow().getId();
    }

    /** Cria um cliente pessoa fisica (pela gestora) e devolve o id. */
    protected long novoCliente(String nome) throws Exception {
        return id(como(GESTORA, post("/api/clientes", "{\"nome\":\"" + nome + "\",\"tipo\":\"PF\"}")), "$.id");
    }

    protected static MockHttpServletRequestBuilder get(String url) { return MockMvcRequestBuilders.get(url); }
    protected static MockHttpServletRequestBuilder patch(String url, String json) {
        return MockMvcRequestBuilders.patch(url).contentType(MediaType.APPLICATION_JSON).content(json);
    }
    protected static MockHttpServletRequestBuilder delete(String url) { return MockMvcRequestBuilders.delete(url); }

    protected static MockHttpServletRequestBuilder post(String url, String json) {
        return MockMvcRequestBuilders.post(url).contentType(MediaType.APPLICATION_JSON).content(json);
    }

    protected static MockHttpServletRequestBuilder put(String url, String json) {
        return MockMvcRequestBuilders.put(url).contentType(MediaType.APPLICATION_JSON).content(json);
    }
}
