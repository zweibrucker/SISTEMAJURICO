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
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;

import static br.com.projetoadv.cliente.Vinculos.texto;
import static br.com.projetoadv.config.Erro.*;

/** Processos: CRUD e ficha (com agenda, tarefas e financeiro vinculados). /api/processos/opcoes fica no modulo agenda. */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/processos")
public class ProcessoController {

    public record ProcessoRequest(
            Processo.Tipo tipo,
            @Size(max = 40) String numero,
            @Size(max = 200) String titulo,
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
        String numero = numero(req);
        if (numero != null && processos.existsByNumero(numero)) throw invalido(jaExiste(req));
        var p = new Processo(numero, cliente, null, null, null);
        aplicar(p, req);
        return ProcessoDto.de(processos.save(p));
    }

    @PutMapping("/{id:\\d+}")
    @Transactional
    public ProcessoDto atualizar(@PathVariable Long id, @Valid @RequestBody ProcessoRequest req) {
        var p = vinculos.processo(id);
        String numero = numero(req);
        if (numero != null && processos.existsByNumeroAndIdNot(numero, id)) throw invalido(jaExiste(req));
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
                    + "Altere o status (Arquivado, Encerrado, Concluído ou Cancelado) em vez de excluir.");
        }
        return ResponseEntity.noContent().build();
    }

    private void aplicar(Processo p, ProcessoRequest r) {
        var tipo = tipo(r);
        String titulo = texto(r.titulo());
        if (tipo != Processo.Tipo.JUDICIAL && titulo == null) throw invalido("Informe o título do serviço.");
        var status = r.status() == null ? Processo.Status.ATIVO : r.status();
        var permitidos = tipo == Processo.Tipo.JUDICIAL ? STATUS_JUDICIAL : STATUS_SERVICO;
        if (!permitidos.contains(status)) throw invalido("Status inválido para este tipo.");
        p.setTipo(tipo);
        p.setTitulo(titulo);
        p.setResponsavel(vinculos.usuarioOpcional(r.responsavelId(), "Responsável não encontrado."));
        p.setArea(texto(r.area()));
        // Vara/tribunal no judicial, orgao no administrativo
        p.setVara(tipo == Processo.Tipo.JUDICIAL || tipo == Processo.Tipo.ADMINISTRATIVO ? texto(r.vara()) : null);
        p.setParteContraria(texto(r.parteContraria()));
        p.setPosicao(tipo == Processo.Tipo.JUDICIAL ? texto(r.posicao()) : null);
        p.setValorCausa(tipo == Processo.Tipo.JUDICIAL ? r.valorCausa() : null);
        p.setDescricao(texto(r.descricao()));
        p.setStatus(status);
        p.setProximoPrazo(r.proximoPrazo());
        p.setDescricaoPrazo(r.proximoPrazo() == null ? null : texto(r.descricaoPrazo()));
    }

    private static final Set<Processo.Status> STATUS_JUDICIAL = EnumSet.of(
            Processo.Status.ATIVO, Processo.Status.SUSPENSO, Processo.Status.ARQUIVADO, Processo.Status.ENCERRADO);
    private static final Set<Processo.Status> STATUS_SERVICO = EnumSet.of(
            Processo.Status.ATIVO, Processo.Status.AGUARDANDO_CLIENTE, Processo.Status.CONCLUIDO, Processo.Status.CANCELADO);

    private static Processo.Tipo tipo(ProcessoRequest r) {
        return r.tipo() == null ? Processo.Tipo.JUDICIAL : r.tipo();
    }

    /** Numero CNJ (obrigatorio no judicial), protocolo (opcional no administrativo); os demais nao tem numero. */
    private static String numero(ProcessoRequest r) {
        String n = r.numero() == null ? "" : r.numero().trim();
        return switch (tipo(r)) {
            case JUDICIAL -> {
                if (n.isEmpty()) throw invalido("Informe o número do processo.");
                yield n.replaceAll("\\s+", "");
            }
            case ADMINISTRATIVO -> n.isEmpty() ? null : n.replaceAll("\\s+", " ");
            default -> null;
        };
    }

    private static String jaExiste(ProcessoRequest r) {
        return tipo(r) == Processo.Tipo.JUDICIAL ? "Já existe um processo com este número."
                : "Já existe um processo com este número de protocolo.";
    }
}
