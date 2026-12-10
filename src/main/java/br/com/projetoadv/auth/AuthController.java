package br.com.projetoadv.auth;

import br.com.projetoadv.model.Usuario;
import br.com.projetoadv.repository.UsuarioRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    /**
     * Advogado: nome, OAB (estado + numero), e-mail, telefone.
     * Administrativo: nome, CPF, OAB opcional, e-mail, telefone, estado.
     */
    /** Campos na mesma ordem da tela de cadastro (o primeiro erro avisado e o de cima). */
    public record CadastroRequest(
            @NotNull(message = "Informe a função") Usuario.Perfil perfil,
            @NotBlank(message = "Informe o nome completo") String nome,
            String cpf,
            @NotBlank(message = "Selecione o estado") String uf,
            String oabNumero,
            @NotBlank(message = "Informe o e-mail") @Email(message = "E-mail inválido") String email,
            @NotBlank(message = "Informe o telefone") String telefone,
            @NotBlank(message = "Informe a senha") @Size(min = 8, message = "A senha precisa ter pelo menos 8 caracteres") String senha) {}

    public record CadastroResponse(boolean aprovado, String mensagem) {}

    private final UsuarioRepository usuarios;
    private final PasswordEncoder encoder;
    private final ColaboradorService colaboradores;

    /**
     * Cria uma conta. Se ainda nao existe gestor ativo (sistema novo), a conta ja nasce
     * ativa e como gestor; caso contrario fica aguardando aprovacao.
     */
    @PostMapping("/cadastro")
    @Transactional
    public CadastroResponse cadastrar(@Valid @RequestBody CadastroRequest req) {
        var u = new Usuario(req.nome().trim(), req.email(), encoder.encode(req.senha()), req.perfil());
        colaboradores.aplicar(u, new ColaboradorService.Dados(req.nome(), req.email(), req.perfil(),
                req.telefone(), req.uf(), req.oabNumero(), req.cpf()));

        boolean primeiro = !usuarios.existsByGestorTrueAndAtivoTrue();
        u.setAtivo(primeiro);
        u.setGestor(primeiro);
        usuarios.save(u);

        return primeiro
                ? new CadastroResponse(true, "Conta criada. Você é o gestor do sistema.")
                : new CadastroResponse(false, "Cadastro enviado. Aguarde a aprovação do gestor do escritório.");
    }

    /** Dados do usuario logado. */
    @GetMapping("/me")
    public UsuarioDto me(Usuario eu) {
        if (eu == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return UsuarioDto.de(eu, true);
    }

    /** Garante que o cookie do token CSRF exista antes de um POST. */
    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken token) {
        return Map.of("token", token.getToken());
    }
}
