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
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

/**
 * Base dos testes da API: sobe o sistema inteiro com banco em memoria (src/test/resources/config)
 * e cria duas pessoas: uma gestora e uma colaboradora comum.
 * Uso: {@code como(GESTORA, get("/api/feriados")).andExpect(status().isOk());}
 */
@SpringBootTest
@AutoConfigureMockMvc
public abstract class TesteApi {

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
    protected ResultActions como(String email, MockHttpServletRequestBuilder req) throws Exception {
        return mvc.perform(req.with(user(detalhes.loadUserByUsername(email))).with(csrf()));
    }

    protected static MockHttpServletRequestBuilder get(String url) { return MockMvcRequestBuilders.get(url); }
    protected static MockHttpServletRequestBuilder delete(String url) { return MockMvcRequestBuilders.delete(url); }

    protected static MockHttpServletRequestBuilder post(String url, String json) {
        return MockMvcRequestBuilders.post(url).contentType(MediaType.APPLICATION_JSON).content(json);
    }

    protected static MockHttpServletRequestBuilder put(String url, String json) {
        return MockMvcRequestBuilders.put(url).contentType(MediaType.APPLICATION_JSON).content(json);
    }
}
