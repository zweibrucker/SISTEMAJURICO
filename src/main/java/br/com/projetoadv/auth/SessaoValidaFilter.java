package br.com.projetoadv.auth;

import br.com.projetoadv.repository.UsuarioRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;

/**
 * A cada requisicao, confere se o usuario logado ainda existe, esta ativo e tem os mesmos papeis.
 * Se o gestor excluiu, desativou, trocou o e-mail ou mudou a funcao/acesso de alguem,
 * a sessao dessa pessoa e encerrada na hora (ela precisa entrar de novo).
 */
@RequiredArgsConstructor
public class SessaoValidaFilter extends OncePerRequestFilter {

    private final UsuarioRepository usuarios;

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken)) {
            boolean valida = usuarios.findByEmail(auth.getName())
                    .filter(u -> u.isAtivo())
                    .map(u -> ColaboradorService.papeis(u).equals(papeisDaSessao(auth)))
                    .orElse(false);
            if (!valida) {
                SecurityContextHolder.clearContext();
                var sessao = req.getSession(false);
                if (sessao != null) sessao.invalidate();
                if (req.getRequestURI().startsWith("/api/")) {
                    res.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                } else {
                    res.sendRedirect("/login.html");
                }
                return;
            }
        }
        chain.doFilter(req, res);
    }

    private static Set<String> papeisDaSessao(Authentication auth) {
        return auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(a -> a.startsWith("ROLE_")) // ignora autoridades extras (ex.: FACTOR_PASSWORD)
                .map(a -> a.substring("ROLE_".length()))
                .collect(Collectors.toCollection(TreeSet::new));
    }
}
