package br.com.projetoadv.auth;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Cadastro, aprovacao, login e logout de verdade (formulario de login + sessao + CSRF).
 * Banco proprio e vazio: a primeira conta criada vira gestora.
 */
@SpringBootTest(properties = {"spring.profiles.active=teste", "spring.datasource.url=jdbc:h2:mem:auth-fluxo;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa", "spring.datasource.password="})
@AutoConfigureMockMvc
class AuthFluxoTest {

    @Autowired MockMvc mvc;

    private ResultActions cadastro(String json) throws Exception {
        return mvc.perform(post("/api/auth/cadastro").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private ResultActions login(MockHttpSession s, String email, String senha) throws Exception {
        return mvc.perform(post("/api/auth/login").session(s).with(csrf()).param("email", email).param("senha", senha));
    }

    @Test
    void fluxoCompleto() throws Exception {
        String ana = "{\"perfil\":\"ADVOGADO\",\"nome\":\"Ana Ribeiro\",\"uf\":\"SP\",\"oabNumero\":\"123.456\",\"email\":\"Ana@Teste.local\",\"telefone\":\"(11) 98765-4321\",\"senha\":\"senha12345\"}";

        // Sem token CSRF o servidor recusa
        mvc.perform(post("/api/auth/cadastro").contentType(MediaType.APPLICATION_JSON).content(ana)).andExpect(status().isForbidden());

        // Validacoes do cadastro
        cadastro(ana.replace("\"oabNumero\":\"123.456\"", "\"oabNumero\":null")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erro").value("Informe o número da OAB."));
        cadastro(ana.replace("\"uf\":\"SP\"", "\"uf\":\"\"")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erro").value("Selecione o estado"));
        cadastro(ana.replace("(11) 98765-4321", "1234")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erro").value(containsString("Telefone inválido")));

        // Primeira conta: gestora, ja aprovada
        cadastro(ana).andExpect(status().isOk()).andExpect(jsonPath("$.aprovado").value(true));
        cadastro(ana).andExpect(status().is4xxClientError()); // e-mail repetido

        String fabi = "{\"perfil\":\"ADMIN\",\"nome\":\"Fabiana Souza\",\"cpf\":\"111.111.111-11\",\"uf\":\"RJ\",\"email\":\"fabi@teste.local\",\"telefone\":\"(21) 3333-4444\",\"senha\":\"senha12345\"}";
        cadastro(fabi).andExpect(status().isBadRequest()).andExpect(jsonPath("$.erro").value("CPF inválido."));
        cadastro(fabi.replace("111.111.111-11", "529.982.247-25")).andExpect(status().isOk()).andExpect(jsonPath("$.aprovado").value(false));

        // Sem login: API responde 401
        mvc.perform(get("/api/dashboard")).andExpect(status().isUnauthorized());

        // Conta pendente nao entra; senha errada nao entra
        login(new MockHttpSession(), "fabi@teste.local", "senha12345").andExpect(status().isUnauthorized());
        login(new MockHttpSession(), "ana@teste.local", "errada123").andExpect(status().isUnauthorized());

        // Gestora entra (e-mail sem diferenca de maiusculas)
        var sAna = new MockHttpSession();
        login(sAna, "ANA@teste.local", "senha12345").andExpect(status().isOk());
        mvc.perform(get("/api/auth/me").session(sAna)).andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Ana Ribeiro")).andExpect(jsonPath("$.gestor").value(true));

        // Gestora aprova a Fabiana
        String lista = mvc.perform(get("/api/usuarios").session(sAna)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        int idFabi = com.jayway.jsonpath.JsonPath.<java.util.List<Integer>>read(lista, "$[?(@.email == 'fabi@teste.local')].id").get(0);
        mvc.perform(put("/api/usuarios/" + idFabi).session(sAna).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"ativo\":true}"))
                .andExpect(status().isOk());

        // Fabiana entra, ve colaboradores mas nao a area do gestor
        var sFabi = new MockHttpSession();
        login(sFabi, "fabi@teste.local", "senha12345").andExpect(status().isOk());
        mvc.perform(get("/api/colaboradores").session(sFabi)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        mvc.perform(get("/api/usuarios").session(sFabi)).andExpect(status().isForbidden());

        // Logout encerra a sessao
        mvc.perform(post("/api/auth/logout").session(sFabi).with(csrf())).andExpect(status().isOk());
        mvc.perform(get("/api/auth/me").session(sFabi)).andExpect(status().isUnauthorized());
    }

    @Test
    void paginasPublicasEProtegidas() throws Exception {
        mvc.perform(get("/login.html")).andExpect(status().isOk());
        mvc.perform(get("/assets/js/api.js")).andExpect(status().isOk()).andExpect(header().string("Cache-Control", containsString("no-cache")));
        mvc.perform(get("/assets/js/pages/colaboradores.js")).andExpect(status().is3xxRedirection());
    }
}
