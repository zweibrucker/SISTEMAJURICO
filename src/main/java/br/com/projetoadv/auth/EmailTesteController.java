package br.com.projetoadv.auth;

import br.com.projetoadv.model.Usuario;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

/**
 * "Testar e-mail" (tela Colaboradores, so gestor - regra /api/usuarios/** no SecurityConfig):
 * manda uma mensagem para o proprio e-mail de quem testou, para conferir a configuracao SPRING_MAIL_*.
 */
@Slf4j
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/usuarios/email-teste")
public class EmailTesteController {

    private final ObjectProvider<JavaMailSender> correio;

    @Value("${jura.email.remetente:${spring.mail.username:}}")
    private String remetente;

    @GetMapping
    public Map<String, Object> situacao() {
        return Map.of("configurado", correio.getIfAvailable() != null, "remetente", remetente == null ? "" : remetente);
    }

    @PostMapping
    public Map<String, String> enviar(Usuario eu) {
        JavaMailSender envio = correio.getIfAvailable();
        if (envio == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "O envio de e-mails ainda não foi configurado. Rode o configurar-email.ps1 e reinicie o sistema.");
        }
        var msg = new SimpleMailMessage();
        if (remetente != null && !remetente.isBlank()) msg.setFrom(remetente);
        msg.setTo(eu.getEmail());
        msg.setSubject("Jura · Teste de envio de e-mail");
        msg.setText("Olá, " + eu.getNome() + ".\n\nEste é um teste do Jura: o envio de e-mails está funcionando.\n"
                + "Agora o \"Esqueci minha senha\" já consegue mandar o link para criar uma senha nova.\n\n"
                + "Jura · Júlia Raiane Lima Advocacia");
        try {
            envio.send(msg);
        } catch (MailAuthenticationException e) {
            log.warn("Teste de e-mail: login recusado: {}", e.getMessage());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "O Gmail recusou o login. Confira o e-mail e use uma \"senha de app\" (não a senha normal da conta).");
        } catch (MailException e) {
            log.warn("Teste de e-mail falhou: {}", e.getMessage());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Não foi possível enviar: " + e.getMessage());
        }
        return Map.of("mensagem", "E-mail de teste enviado para " + eu.getEmail() + ". Confira a caixa de entrada (e o spam).");
    }
}
