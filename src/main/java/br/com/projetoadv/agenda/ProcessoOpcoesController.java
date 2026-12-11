package br.com.projetoadv.agenda;

import br.com.projetoadv.repository.ProcessoRepository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;

/**
 * Lista enxuta de processos para campos de selecao (ex.: vincular atividade a um processo).
 * O cadastro completo de processos vira com o modulo de Clientes.
 */
@RequiredArgsConstructor
@RestController
public class ProcessoOpcoesController {

    public record ProcessoOpcao(Long id, String numero, Long clienteId, String cliente) {}

    private final ProcessoRepository processos;

    @GetMapping("/api/processos/opcoes")
    @Transactional(readOnly = true)
    public List<ProcessoOpcao> opcoes() {
        return processos.findAll().stream()
                .map(p -> new ProcessoOpcao(p.getId(), p.referenciaComTipo(), p.getCliente().getId(), p.getCliente().getNome()))
                .sorted(Comparator.comparing(ProcessoOpcao::cliente, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }
}
