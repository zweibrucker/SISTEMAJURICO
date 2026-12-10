package br.com.projetoadv.auth;

import br.com.projetoadv.model.RedefinicaoSenha;
import br.com.projetoadv.model.Usuario;
import br.com.projetoadv.repository.RedefinicaoSenhaRepository;
import br.com.projetoadv.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;

import static br.com.projetoadv.config.Erro.invalido;

/**
 * "Esqueci minha senha" (rotas publicas, sem login):
 * 1) POST /api/auth/senha/esqueci {email}: envia por e-mail um link de uso unico, valido por 30 minutos;
 * 2) GET  /api/auth/senha/link/{codigo}: a tela confere se o link ainda vale;
 * 3) POST /api/auth/senha/redefinir {codigo, senha}: grava a senha nova.
 * A resposta do passo 1 e sempre a mesma, exista ou nao a conta (nao revela quem esta cadastrado).
 * O envio usa a conta de e-mail configurada em spring.mail.* (ver README).
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/auth/senha")
public class SenhaController {

    static final int VALIDADE_MINUTOS = 30;
    /** Novo pedido para a mesma pessoa antes disso nao gera outro e-mail (evita abuso). */
    static final int INTERVALO_SEGUNDOS = 60;
    static final String RESPOSTA = "Se este e-mail estiver cadastrado e ativo, você vai receber em instantes "
            + "um link para criar uma senha nova (vale por " + VALIDADE_MINUTOS + " minutos). Confira também o spam.";

    public record EsqueciRequest(String email) {}
    public record RedefinirRequest(String codigo, String senha) {}

    private static final Logger log = LoggerFactory.getLogger(SenhaController.class);
    private static final SecureRandom ALEATORIO = new SecureRandom();

    private final UsuarioRepository usuarios;
    private final RedefinicaoSenhaRepository pedidos;
    private final PasswordEncoder encoder;
    private final ObjectProvider<JavaMailSender> correio;

    /** Endereco do sistema usado no link (ex.: https://jura.seudominio.com.br). */
    @Value("${jura.endereco:http://localhost:8080}")
    private String endereco;
    @Value("${jura.email.remetente:${spring.mail.username:}}")
    private String remetente;

    @PostMapping("/esqueci")
    @Transactional
    public Map<String, String> esqueci(@RequestBody EsqueciRequest r) {
        if (r.email() == null || r.email().isBlank()) throw invalido("Informe o e-mail.");
        JavaMailSender envio = correio.getIfAvailable();
        if (envio == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "O envio de e-mails ainda não foi configurado no sistema. Peça à gestora para redefinir sua senha.");
        }
        var agora = LocalDateTime.now();
        var u = usuarios.findByEmail(r.email().trim().toLowerCase()).filter(Usuario::isAtivo).orElse(null);
        if (u == null) return Map.of("mensagem", RESPOSTA);

        var abertos = pedidos.findByUsuarioIdAndUsadoEmIsNull(u.getId());
        if (abertos.stream().anyMatch(p -> p.getCriadoEm().isAfter(agora.minusSeconds(INTERVALO_SEGUNDOS)))) {
            return Map.of("mensagem", RESPOSTA);
        }
        abertos.forEach(p -> p.setUsadoEm(agora)); // so o link mais novo vale

        String codigo = novoCodigo();
        var p = new RedefinicaoSenha();
        p.setUsuario(u);
        p.setCodigoHash(resumo(codigo));
        p.setExpiraEm(agora.plusMinutes(VALIDADE_MINUTOS));
        pedidos.save(p);

        var msg = new SimpleMailMessage();
        if (remetente != null && !remetente.isBlank()) msg.setFrom(remetente);
        msg.setTo(u.getEmail());
        msg.setSubject("Jura · Criar uma senha nova");
        msg.setText("Olá, " + u.getNome() + ".\n\n"
                + "Recebemos um pedido para criar uma senha nova no Jura. Para continuar, abra o link abaixo:\n\n"
                + link(codigo) + "\n\n"
                + "O link vale por " + VALIDADE_MINUTOS + " minutos e só pode ser usado uma vez.\n"
                + "Se não foi você que pediu, ignore este e-mail: sua senha continua a mesma.\n\n"
                + "Jura · Júlia Raiane Lima Advocacia");
        try {
            envio.send(msg);
        } catch (MailException e) {
            log.error("Não foi possível enviar o e-mail de nova senha: {}", e.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Não foi possível enviar o e-mail agora. Tente de novo em alguns minutos ou peça à gestora para redefinir sua senha.");
        }
        return Map.of("mensagem", RESPOSTA);
    }

    @GetMapping("/link/{codigo}")
    @Transactional(readOnly = true)
    public Map<String, Object> conferir(@PathVariable String codigo) {
        var p = pedidos.findByCodigoHash(resumo(codigo)).filter(x -> x.valido(LocalDateTime.now()));
        return p.<Map<String, Object>>map(x -> Map.of("valido", true, "email", x.getUsuario().getEmail()))
                .orElse(Map.of("valido", false));
    }

    @PostMapping("/redefinir")
    @Transactional
    public Map<String, String> redefinir(@RequestBody RedefinirRequest r) {
        if (r.senha() == null || r.senha().length() < 8) throw invalido("A senha precisa ter pelo menos 8 caracteres.");
        var agora = LocalDateTime.now();
        var p = pedidos.findByCodigoHash(resumo(r.codigo() == null ? "" : r.codigo()))
                .filter(x -> x.valido(agora))
                .orElseThrow(() -> invalido("Este link não vale mais (já foi usado ou passou de "
                        + VALIDADE_MINUTOS + " minutos). Peça um novo em \"Esqueci minha senha\"."));
        var u = p.getUsuario();
        if (!u.isAtivo()) throw invalido("Esta conta está desativada. Fale com a gestora do escritório.");
        u.setSenhaHash(encoder.encode(r.senha()));
        pedidos.findByUsuarioIdAndUsadoEmIsNull(u.getId()).forEach(x -> x.setUsadoEm(agora));
        return Map.of("mensagem", "Senha alterada. Entre com a senha nova.", "email", u.getEmail());
    }

    String link(String codigo) {
        return endereco.replaceAll("/+$", "") + "/login.html?redefinir=" + codigo;
    }

    private static String novoCodigo() {
        byte[] b = new byte[32];
        ALEATORIO.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    static String resumo(String codigo) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(codigo.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
