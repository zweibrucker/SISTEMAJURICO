package br.com.projetoadv.config;

import br.com.projetoadv.model.Usuario;
import br.com.projetoadv.repository.UsuarioRepository;
import org.springframework.core.MethodParameter;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;
import lombok.RequiredArgsConstructor;

/**
 * Permite receber a pessoa logada direto como parametro nos controllers:
 * {@code public X criar(@RequestBody Req req, Usuario eu)}.
 */
@RequiredArgsConstructor
@Component
public class UsuarioLogado implements HandlerMethodArgumentResolver, WebMvcConfigurer {

    private final UsuarioRepository usuarios;

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(this);
    }

    @Override
    public boolean supportsParameter(MethodParameter p) {
        return p.getParameterType() == Usuario.class;
    }

    @Override
    public Usuario resolveArgument(MethodParameter p, ModelAndViewContainer m, NativeWebRequest r, WebDataBinderFactory b) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth == null ? null : usuarios.findByEmail(auth.getName()).orElse(null);
    }
}
