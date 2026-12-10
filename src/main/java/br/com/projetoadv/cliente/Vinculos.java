package br.com.projetoadv.cliente;

import br.com.projetoadv.model.Cliente;
import br.com.projetoadv.model.Processo;
import br.com.projetoadv.model.Usuario;
import br.com.projetoadv.repository.ClienteRepository;
import br.com.projetoadv.repository.ProcessoRepository;
import br.com.projetoadv.repository.UsuarioRepository;
import org.springframework.stereotype.Component;
import lombok.RequiredArgsConstructor;

import static br.com.projetoadv.config.Erro.invalido;
import static br.com.projetoadv.config.Erro.naoEncontrado;

/** Carrega cliente/processo/usuario com mensagens de erro padronizadas. */
@RequiredArgsConstructor
@Component
public class Vinculos {

    private final ClienteRepository clientes;
    private final ProcessoRepository processos;
    private final UsuarioRepository usuarios;

    /** Cliente da URL: 404 se nao existir. */
    public Cliente cliente(Long id) {
        return clientes.findById(id).orElseThrow(() -> naoEncontrado("Cliente não encontrado."));
    }

    /** Cliente informado no corpo: 400 se nao existir; null se nao informado. */
    public Cliente clienteOpcional(Long id) {
        return id == null ? null : clientes.findById(id).orElseThrow(() -> invalido("Cliente não encontrado."));
    }

    public Processo processo(Long id) {
        return processos.findById(id).orElseThrow(() -> naoEncontrado("Processo não encontrado."));
    }

    /** Processo opcional que, se informado, precisa pertencer ao cliente. */
    public Processo processoDoCliente(Long processoId, Cliente cliente) {
        if (processoId == null) return null;
        var p = processos.findById(processoId).orElseThrow(() -> invalido("Processo não encontrado."));
        if (cliente != null && !p.getCliente().getId().equals(cliente.getId())) {
            throw invalido("O processo selecionado não pertence a este cliente.");
        }
        return p;
    }

    public Usuario usuarioOpcional(Long id, String mensagem) {
        return id == null ? null : usuarios.findById(id).orElseThrow(() -> invalido(mensagem));
    }

    /** Texto aparado; vazio vira null. */
    public static String texto(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
