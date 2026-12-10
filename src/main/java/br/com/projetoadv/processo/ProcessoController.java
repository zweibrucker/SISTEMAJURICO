package br.com.projetoadv.processo;

import br.com.projetoadv.agenda.AtividadeDto;
import br.com.projetoadv.cliente.Vinculos;
import br.com.projetoadv.financeiro.LancamentoDto;
import br.com.projetoadv.model.Processo;
import br.com.projetoadv.repository.EventoRepository;
import br.com.projetoadv.repository.LancamentoRepository;
import br.com.projetoadv.repository.MovimentacaoRepository;
import br.com.projetoadv.repository.ProcessoRepository;
import br.com.projetoadv.repository.PublicacaoRepository;
import br.com.projetoadv.repository.TarefaRepository;
import br.com.projetoadv.tarefa.TarefaDto;
import br.com.projetoadv.tarefa.TarefaService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;

import static br.com.projetoadv.cliente.Vinculos.texto;
import static br.com.projetoadv.config.Erro.*;

/** Processos: CRUD e ficha (com agenda, tarefas e financeiro vinculados). /api/processos/opcoes fica no modulo agenda. */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/processos")
public class ProcessoController {

    public record ProcessoRequest(
            @NotBlank(message = "Informe o número do processo") @Size(max = 40) String numero,
            @NotNull(message = "Informe o cliente") Long clienteId,
            Long responsavelId,
            @Size(max = 80) String area,
            @Size(max = 200) String vara,
            @Size(max = 200) String parteContraria,
            @Size(max = 40) String posicao,
            @DecimalMin(value = "0", message = "Valor da causa inválido") BigDecimal valorCausa,
            @Size(max = 2000) String descricao,
            Processo.Status status,
            LocalDate proximoPrazo,
            @Size(max = 200) String descricaoPrazo) {}

    public record ProcessoDetalhe(ProcessoDto processo, List<AtividadeDto> atividades,
                                  List<TarefaDto> tarefas, List<LancamentoDto> lancamentos) {}

    private final ProcessoRepository processos;
    private final EventoRepository eventos;
    private final TarefaRepository tarefas;
    private final LancamentoRepository lancamentos;
    private final MovimentacaoRepository movimentacoes;
    private final PublicacaoRepository publicacoes;
    private final Vinculos vinculos;
    private final TarefaService tarefaService;

    /** Processos de um cliente: /api/processos?cliente=5 */
    @GetMapping
    @Transactional(readOnly = true)
    public List<ProcessoDto> listar(@RequestParam("cliente") Long clienteId) {
        return processos.findByClienteIdOrderByCriadoEmDesc(clienteId).stream().map(ProcessoDto::de).toList();
    }

    @GetMapping("/{id:\\d+}")
    @Transactional(readOnly = true)
    public ProcessoDetalhe ficha(@PathVariable Long id) {
        var p = vinculos.processo(id);
        return new ProcessoDetalhe(
                ProcessoDto.de(p),
                eventos.findByProcessoIdOrderByInicioDesc(id).stream().map(AtividadeDto::de).toList(),
                tarefaService.dtos(tarefas.findByProcessoIdOrderByStatusAscPrazoAsc(id)),
                lancamentos.findByProcessoIdOrderByVencimentoAsc(id).stream().map(LancamentoDto::de).toList());
    }

    @PostMapping
    @Transactional
    public ProcessoDto criar(@Valid @RequestBody ProcessoRequest req) {
        var cliente = vinculos.clienteOpcional(req.clienteId());
        String numero = numero(req.numero());
        if (processos.existsByNumero(numero)) throw invalido("Já existe um processo com este número.");
        var p = new Processo(numero, cliente, null, null, null);
        aplicar(p, req);
        return ProcessoDto.de(processos.save(p));
    }

    @PutMapping("/{id:\\d+}")
    @Transactional
    public ProcessoDto atualizar(@PathVariable Long id, @Valid @RequestBody ProcessoRequest req) {
        var p = vinculos.processo(id);
        String numero = numero(req.numero());
        if (processos.existsByNumeroAndIdNot(numero, id)) throw invalido("Já existe um processo com este número.");
        if (!p.getCliente().getId().equals(req.clienteId())) {
            p.setCliente(vinculos.clienteOpcional(req.clienteId()));
        }
        p.setNumero(numero);
        aplicar(p, req);
        return ProcessoDto.de(p);
    }

    /** Somente gestores (regra no SecurityConfig). */
    @DeleteMapping("/{id:\\d+}")
    @Transactional
    public ResponseEntity<Void> excluir(@PathVariable Long id) {
        var p = vinculos.processo(id);
        try {
            // Andamentos trazidos do DataJud saem junto; intimacoes do DJEN ficam, sem o vinculo
            movimentacoes.excluirDoProcesso(p.getId());
            publicacoes.desvincularProcesso(p.getId());
            processos.delete(p);
            processos.flush();
        } catch (DataIntegrityViolationException e) {
            throw conflito("Este processo possui registros vinculados "
                    + "(agenda, tarefas, atendimentos, arquivos, cálculos ou financeiro). "
                    + "Altere o status para Arquivado ou Encerrado em vez de excluir.");
        }
        return ResponseEntity.noContent().build();
    }

    private void aplicar(Processo p, ProcessoRequest r) {
        p.setResponsavel(vinculos.usuarioOpcional(r.responsavelId(), "Responsável não encontrado."));
        p.setArea(texto(r.area()));
        p.setVara(texto(r.vara()));
        p.setParteContraria(texto(r.parteContraria()));
        p.setPosicao(texto(r.posicao()));
        p.setValorCausa(r.valorCausa());
        p.setDescricao(texto(r.descricao()));
        p.setStatus(r.status() == null ? Processo.Status.ATIVO : r.status());
        p.setProximoPrazo(r.proximoPrazo());
        p.setDescricaoPrazo(r.proximoPrazo() == null ? null : texto(r.descricaoPrazo()));
    }

    private static String numero(String n) {
        return n.trim().replaceAll("\\s+", "");
    }
}
