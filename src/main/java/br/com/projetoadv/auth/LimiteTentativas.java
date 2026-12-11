package br.com.projetoadv.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Freio contra adivinhacao de senha e abuso das telas publicas (sistema aberto na internet):
 * - login: 5 senhas erradas para o mesmo e-mail a partir do mesmo endereco bloqueiam por 15 minutos;
 *   30 erros do mesmo endereco (qualquer e-mail) tambem bloqueiam;
 * - cadastro e "Esqueci minha senha": ate 10 pedidos a cada 15 minutos por endereco.
 * Fica so na memoria: reiniciar o sistema zera as contagens.
 */
public class LimiteTentativas extends OncePerRequestFilter {

    static final int ERROS_POR_EMAIL = 5;
    static final int ERROS_POR_ENDERECO = 30;
    static final int PEDIDOS_PUBLICOS = 10;
    static final Duration JANELA = Duration.ofMinutes(15);

    private record Contagem(int vezes, Instant desde) {}

    private final Map<String, Contagem> contagens = new ConcurrentHashMap<>();

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        if ("POST".equals(req.getMethod())) {
            String uri = req.getRequestURI();
            String ip = req.getRemoteAddr();
            if (uri.equals("/api/auth/login")) {
                String email = emailDe(req);
                if (passou("login:" + ip + "|" + email, ERROS_POR_EMAIL) || passou("ip:" + ip, ERROS_POR_ENDERECO)) {
                    recusar(res);
                    return;
                }
            } else if (uri.equals("/api/auth/cadastro") || uri.startsWith("/api/auth/senha/")) {
                if (contar("pub:" + ip) > PEDIDOS_PUBLICOS) {
                    recusar(res);
                    return;
                }
            }
        }
        chain.doFilter(req, res);
    }

    /** Chamado quando a senha esta errada. */
    public void falhou(HttpServletRequest req) {
        String ip = req.getRemoteAddr();
        contar("login:" + ip + "|" + emailDe(req));
        contar("ip:" + ip);
    }

    /** Chamado quando o login da certo: zera os erros daquele e-mail naquele endereco. */
    public void entrou(HttpServletRequest req) {
        contagens.remove("login:" + req.getRemoteAddr() + "|" + emailDe(req));
    }

    private static String emailDe(HttpServletRequest req) {
        String e = req.getParameter("email");
        return e == null ? "" : e.trim().toLowerCase();
    }

    private boolean passou(String chave, int limite) {
        Contagem c = contagens.get(chave);
        return c != null && c.desde().plus(JANELA).isAfter(Instant.now()) && c.vezes() >= limite;
    }

    private int contar(String chave) {
        if (contagens.size() > 50_000) limpar();
        Instant agora = Instant.now();
        return contagens.merge(chave, new Contagem(1, agora), (velha, nova) ->
                velha.desde().plus(JANELA).isBefore(agora) ? nova : new Contagem(velha.vezes() + 1, velha.desde())).vezes();
    }

    private void limpar() {
        Instant limite = Instant.now().minus(JANELA);
        contagens.entrySet().removeIf(e -> e.getValue().desde().isBefore(limite));
    }

    private static void recusar(HttpServletResponse res) throws IOException {
        res.setStatus(429);
        res.setContentType("application/json;charset=UTF-8");
        res.getWriter().write("{\"erro\":\"Muitas tentativas seguidas. Aguarde 15 minutos e tente de novo.\"}");
    }
}
