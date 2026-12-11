package br.com.projetoadv.auth;

import br.com.projetoadv.TesteApi;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** "Enviar e-mail de teste" (Colaboradores): so gestor; sem conta configurada, avisa como configurar. */
class EmailTesteApiTest extends TesteApi {

    @Test
    void semContaConfiguradaAvisaEOBotaoESoDoGestor() throws Exception {
        como(GESTORA, get("/api/usuarios/email-teste"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configurado").value(false));
        como(GESTORA, post("/api/usuarios/email-teste", "{}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.erro").value(containsString("configurar-email.ps1")));

        como(COLABORADORA, get("/api/usuarios/email-teste")).andExpect(status().isForbidden());
        como(COLABORADORA, post("/api/usuarios/email-teste", "{}")).andExpect(status().isForbidden());
    }
}
