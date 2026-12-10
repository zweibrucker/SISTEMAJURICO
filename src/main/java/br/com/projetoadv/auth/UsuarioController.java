package br.com.projetoadv.auth;

import br.com.projetoadv.model.Usuario;
import br.com.projetoadv.repository.UsuarioRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import lombok.RequiredArgsConstructor;

import static br.com.projetoadv.config.Erro.*;

@RequiredArgsConstructor
@RestController
public class UsuarioController {

    public record AlterarAcessoRequest(Boolean ativo, Boolean gestor) {}

    /** Edicao pelo gestor. novaSenha e opcional (vazia = mantem a atual). */
    public record EditarRequest(String nome, String email, Usuario.Perfil perfil, String telefone,
                                String uf, String oabNumero, String cpf, String novaSenha) {}

    private final UsuarioRepository usuarios;
    private final ColaboradorService colaboradores;
    private final PasswordEncoder encoder;

    /** Pagina Colaboradores: qualquer usuario logado ve os colaboradores ativos (sem CPF). */
    @GetMapping("/api/colaboradores")
    public List<UsuarioDto> colaboradores() {
        return usuarios.findByAtivoTrueOrderByNome().stream().map(u -> UsuarioDto.de(u, false)).toList();
    }

    // ----- Daqui para baixo: somente gestores (ver SecurityConfig) -----

    /** Todos, inclusive pendentes, com CPF. */
    @GetMapping("/api/usuarios")
    public List<UsuarioDto> listar() {
        return usuarios.findAllByOrderByAtivoAscNomeAsc().stream().map(u -> UsuarioDto.de(u, true)).toList();
    }

    /** Aprovar/desativar conta e dar/retirar acesso de gestor (nao vale para a propria conta). */
    @PutMapping("/api/usuarios/{id}")
    @Transactional
    public UsuarioDto alterarAcesso(@PathVariable Long id, @RequestBody AlterarAcessoRequest req, Usuario eu) {
        Usuario u = buscar(id);
        if (u.getId().equals(eu.getId())) throw invalido("Você não pode alterar o acesso da sua própria conta.");
        if (req.ativo() != null) u.setAtivo(req.ativo());
        if (req.gestor() != null) u.setGestor(req.gestor());
        return UsuarioDto.de(u, true);
    }

    /** Editar dados cadastrais (o gestor tambem pode editar os proprios dados). */
    @PutMapping("/api/usuarios/{id}/dados")
    @Transactional
    public UsuarioDto editar(@PathVariable Long id, @RequestBody EditarRequest req) {
        Usuario u = buscar(id);
        colaboradores.aplicar(u, new ColaboradorService.Dados(req.nome(), req.email(), req.perfil(),
                req.telefone(), req.uf(), req.oabNumero(), req.cpf()));
        if (req.novaSenha() != null && !req.novaSenha().isBlank()) {
            if (req.novaSenha().length() < 8) throw invalido("A nova senha precisa ter pelo menos 8 caracteres.");
            u.setSenhaHash(encoder.encode(req.novaSenha()));
        }
        return UsuarioDto.de(u, true);
    }

    /**
     * Excluir colaborador. Se ele ja estiver ligado a processos, tarefas, agenda ou comentarios,
     * a exclusao e recusada (para nao perder historico): nesse caso, desative a conta.
     */
    @DeleteMapping("/api/usuarios/{id}")
    @Transactional
    public ResponseEntity<Void> excluir(@PathVariable Long id, Usuario eu) {
        Usuario u = buscar(id);
        if (u.getId().equals(eu.getId())) throw invalido("Você não pode excluir a sua própria conta.");
        try {
            usuarios.delete(u);
            usuarios.flush();
        } catch (DataIntegrityViolationException e) {
            throw conflito("Este colaborador possui registros vinculados (processos, tarefas ou agenda). Desative a conta em vez de excluir.");
        }
        return ResponseEntity.noContent().build();
    }

    private Usuario buscar(Long id) {
        return usuarios.findById(id).orElseThrow(() -> naoEncontrado("Colaborador não encontrado."));
    }
}
