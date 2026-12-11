package br.com.projetoadv.cliente;

import br.com.projetoadv.model.Atendimento;
import br.com.projetoadv.model.Cliente;
import br.com.projetoadv.model.Usuario;
import br.com.projetoadv.repository.AtendimentoRepository;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;

import static br.com.projetoadv.cliente.Vinculos.texto;
import static br.com.projetoadv.config.Erro.*;

/** Historico de atendimentos do cliente. */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/clientes/{clienteId}/atendimentos")
public class AtendimentoController {

    public record AtendimentoRequest(
            @NotNull(message = "Informe a data") LocalDateTime data,
            @NotNull(message = "Informe o canal") Atendimento.Canal canal,
            @NotBlank(message = "Informe o assunto") @Size(max = 200) String assunto,
            @Size(max = 4000) String descricao,
            Long processoId) {}

    public record AtendimentoDto(Long id, LocalDateTime data, String canal, String assunto, String descricao,
                                 Long processoId, String processoNumero, Long autorId, String autorNome) {
        static AtendimentoDto de(Atendimento a) {
            var p = a.getProcesso();
            var u = a.getAutor();
            return new AtendimentoDto(a.getId(), a.getData(), a.getCanal().name(), a.getAssunto(), a.getDescricao(),
                    p == null ? null : p.getId(), p == null ? null : p.referenciaComTipo(),
                    u == null ? null : u.getId(), u == null ? null : u.getNome());
        }
    }

    private final AtendimentoRepository atendimentos;
    private final Vinculos vinculos;

    @GetMapping
    @Transactional(readOnly = true)
    public List<AtendimentoDto> listar(@PathVariable Long clienteId) {
        vinculos.cliente(clienteId);
        return atendimentos.findByClienteIdOrderByDataDesc(clienteId).stream().map(AtendimentoDto::de).toList();
    }

    @PostMapping
    @Transactional
    public AtendimentoDto criar(@PathVariable Long clienteId, @Valid @RequestBody AtendimentoRequest req,
                                Usuario eu) {
        var cliente = vinculos.cliente(clienteId);
        var a = new Atendimento(cliente, eu);
        aplicar(a, cliente, req);
        return AtendimentoDto.de(atendimentos.save(a));
    }

    @PutMapping("/{id}")
    @Transactional
    public AtendimentoDto atualizar(@PathVariable Long clienteId, @PathVariable Long id,
                                    @Valid @RequestBody AtendimentoRequest req) {
        var a = encontrar(clienteId, id);
        aplicar(a, a.getCliente(), req);
        return AtendimentoDto.de(a);
    }

    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<Void> excluir(@PathVariable Long clienteId, @PathVariable Long id) {
        atendimentos.delete(encontrar(clienteId, id));
        return ResponseEntity.noContent().build();
    }

    private void aplicar(Atendimento a, Cliente cliente, AtendimentoRequest r) {
        a.setData(r.data());
        a.setCanal(r.canal());
        a.setAssunto(r.assunto().trim());
        a.setDescricao(texto(r.descricao()));
        a.setProcesso(vinculos.processoDoCliente(r.processoId(), cliente));
    }

    private Atendimento encontrar(Long clienteId, Long id) {
        return atendimentos.findById(id)
                .filter(a -> a.getCliente().getId().equals(clienteId))
                .orElseThrow(() -> naoEncontrado("Atendimento não encontrado."));
    }
}
