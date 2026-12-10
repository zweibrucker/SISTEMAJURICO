package br.com.projetoadv.auth;

import br.com.projetoadv.TesteApi;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** "Esqueci minha senha" com o envio de e-mail simulado (nenhum e-mail sai de verdade). */
class SenhaApiTest extends TesteApi {

    @MockitoBean JavaMailSender correio;
    @Autowired PasswordEncoder encoder;

    /** Rotas publicas: sem login, so com o token CSRF (como a tela de login faz). */
    private ResultActions semLogin(MockHttpServletRequestBuilder req) throws Exception {
        return mvc.perform(req.with(csrf()));
    }

    private String codigoDoUltimoEmail() {
        var msg = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(correio, atLeastOnce()).send(msg.capture());
        var m = Pattern.compile("redefinir=([A-Za-z0-9_-]+)").matcher(msg.getValue().getText());
        assertThat(m.find()).isTrue();
        return m.group(1);
    }

    @Test
    void fluxoCompletoComLinkDeUsoUnico() throws Exception {
        semLogin(post("/api/auth/senha/esqueci", "{\"email\":\"Colaboradora@Teste.local \"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.mensagem").value(SenhaController.RESPOSTA));

        var msg = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(correio).send(msg.capture());
        assertThat(msg.getValue().getTo()).containsExactly(COLABORADORA);
        assertThat(msg.getValue().getText()).contains("http://localhost:8080/login.html?redefinir=");
        String codigo = codigoDoUltimoEmail();

        semLogin(get("/api/auth/senha/link/" + codigo)).andExpect(jsonPath("$.valido").value(true))
                .andExpect(jsonPath("$.email").value(COLABORADORA));
        semLogin(post("/api/auth/senha/redefinir", "{\"codigo\":\"" + codigo + "\",\"senha\":\"curta\"}"))
                .andExpect(status().isBadRequest());
        semLogin(post("/api/auth/senha/redefinir", "{\"codigo\":\"" + codigo + "\",\"senha\":\"senha-nova-123\"}"))
                .andExpect(status().isOk());
        assertThat(encoder.matches("senha-nova-123", usuarios.findByEmail(COLABORADORA).orElseThrow().getSenhaHash())).isTrue();

        // O mesmo link nao vale duas vezes
        semLogin(get("/api/auth/senha/link/" + codigo)).andExpect(jsonPath("$.valido").value(false));
        semLogin(post("/api/auth/senha/redefinir", "{\"codigo\":\"" + codigo + "\",\"senha\":\"outra-senha-456\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void emailNaoCadastradoTemAMesmaRespostaENaoEnviaNada() throws Exception {
        semLogin(post("/api/auth/senha/esqueci", "{\"email\":\"ninguem@teste.local\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.mensagem").value(SenhaController.RESPOSTA));
        verify(correio, never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void pedidoRepetidoEmSeguidaNaoMandaOutroEmail() throws Exception {
        semLogin(post("/api/auth/senha/esqueci", "{\"email\":\"" + GESTORA + "\"}")).andExpect(status().isOk());
        semLogin(post("/api/auth/senha/esqueci", "{\"email\":\"" + GESTORA + "\"}")).andExpect(status().isOk());
        verify(correio, times(1)).send(any(SimpleMailMessage.class));
    }

    @Test
    void codigoInventadoNaoVale() throws Exception {
        semLogin(get("/api/auth/senha/link/codigo-inventado")).andExpect(jsonPath("$.valido").value(false));
        semLogin(post("/api/auth/senha/redefinir", "{\"codigo\":\"codigo-inventado\",\"senha\":\"senha-nova-123\"}"))
                .andExpect(status().isBadRequest());
    }
}
