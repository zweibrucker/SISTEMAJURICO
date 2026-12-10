package br.com.projetoadv.auth;

import br.com.projetoadv.TesteApi;
import org.junit.jupiter.api.Test;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.hamcrest.Matchers.containsString;

/** Sem conta de e-mail configurada (spring.mail.host vazio): o sistema avisa em vez de fingir que enviou. */
class SenhaSemEmailTest extends TesteApi {

    @Test
    void avisaQueOEnvioNaoEstaConfigurado() throws Exception {
        mvc.perform(post("/api/auth/senha/esqueci", "{\"email\":\"" + GESTORA + "\"}").with(csrf()))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.erro").value(containsString("não foi configurado")));
    }
}
