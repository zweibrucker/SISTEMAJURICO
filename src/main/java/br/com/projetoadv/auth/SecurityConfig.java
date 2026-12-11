package br.com.projetoadv.auth;

import br.com.projetoadv.repository.UsuarioRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;

import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
public class SecurityConfig {

    /** Nomes proprios para nao colidir com cookies de outros sistemas rodando em localhost. */
    public static final String CSRF_COOKIE = "ESCRITORIO_XSRF";
    public static final String CSRF_HEADER = "X-ESCRITORIO-XSRF";

    /** Freio contra adivinhacao de senha e abuso das telas publicas. */
    private final LimiteTentativas limite = new LimiteTentativas();

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, UsuarioRepository usuarios) throws Exception {
        var csrfRepo = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrfRepo.setCookieName(CSRF_COOKIE);
        csrfRepo.setHeaderName(CSRF_HEADER);

        http
            .authorizeHttpRequests(auth -> auth
                // Somente o necessario para a tela de login fica publico
                .requestMatchers("/login.html", "/assets/css/**", "/assets/img/**", "/assets/fonts/**", "/assets/js/login.js",
                        "/assets/js/api.js", "/assets/js/util.js",
                        "/favicon.ico", "/error", "/api/saude", "/api/auth/cadastro", "/api/auth/csrf", "/api/auth/senha/**").permitAll()
                .requestMatchers("/api/usuarios/**").hasRole("GESTOR")
                // Excluir cliente ou processo inteiro: somente gestor
                .requestMatchers(HttpMethod.DELETE, "/api/clientes/*", "/api/processos/*").hasRole("GESTOR")
                // Feriados: todos consultam, so o gestor cadastra/exclui
                .requestMatchers(HttpMethod.POST, "/api/feriados/**").hasRole("GESTOR")
                .requestMatchers(HttpMethod.PUT, "/api/feriados/**").hasRole("GESTOR")
                .requestMatchers(HttpMethod.DELETE, "/api/feriados/**").hasRole("GESTOR")
                // Chave de acesso do DataJud: somente gestor
                .requestMatchers(HttpMethod.PUT, "/api/tribunais/chave").hasRole("GESTOR")
                .anyRequest().authenticated())

            .formLogin(form -> form
                .loginPage("/login.html")
                .loginProcessingUrl("/api/auth/login")
                .usernameParameter("email")
                .passwordParameter("senha")
                .successHandler((req, res, auth) -> {
                    limite.entrou(req);
                    res.setStatus(HttpStatus.OK.value());
                })
                .failureHandler((req, res, ex) -> {
                    if (!(ex instanceof DisabledException)) limite.falhou(req);
                    res.setStatus(HttpStatus.UNAUTHORIZED.value());
                    res.setContentType("application/json;charset=UTF-8");
                    res.getWriter().write(ex instanceof DisabledException
                            ? "{\"erro\":\"Seu cadastro ainda não foi aprovado pelo gestor do escritório.\"}"
                            : "{\"erro\":\"E-mail ou senha incorretos.\"}");
                })
                .permitAll())

            .logout(logout -> logout
                .logoutUrl("/api/auth/logout")
                .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler()))

            // Chamadas /api sem login recebem 401 (o JS redireciona); paginas vao para /login.html
            .exceptionHandling(ex -> ex
                .defaultAuthenticationEntryPointFor(
                    new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED),
                    req -> req.getRequestURI().startsWith("/api/"))
                .defaultAuthenticationEntryPointFor(
                    new LoginUrlAuthenticationEntryPoint("/login.html"),
                    req -> !req.getRequestURI().startsWith("/api/")))

            // Protecao CSRF: o token vai no cookie ESCRITORIO_XSRF e o JS o devolve no cabecalho X-ESCRITORIO-XSRF
            .csrf(csrf -> csrf
                .csrfTokenRepository(csrfRepo)
                .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler())
                .ignoringRequestMatchers(req -> req.getRequestURI().startsWith("/h2-console")))

            // Necessario para o console do H2 (usa frames)
            .headers(h -> h.frameOptions(f -> f.sameOrigin()))

            // Encerra na hora a sessao de quem foi excluido, desativado ou teve a funcao alterada
            .addFilterBefore(new SessaoValidaFilter(usuarios), AuthorizationFilter.class)
            .addFilterBefore(limite, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder(); // bcrypt
    }

    @Bean
    UserDetailsService userDetailsService(UsuarioRepository usuarios) {
        return email -> usuarios.findByEmail(email.trim().toLowerCase())
                .map(u -> User.withUsername(u.getEmail())
                        .password(u.getSenhaHash())
                        .disabled(!u.isAtivo())
                        .roles(ColaboradorService.papeis(u).toArray(String[]::new))
                        .build())
                .orElseThrow(() -> new UsernameNotFoundException(email));
    }
}
