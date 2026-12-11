package br.com.projetoadv.tarefa;

import br.com.projetoadv.arquivo.Armazenamento;
import br.com.projetoadv.cliente.Vinculos;
import br.com.projetoadv.model.SubTarefa;
import br.com.projetoadv.model.Tarefa;
import br.com.projetoadv.model.Usuario;
import br.com.projetoadv.repository.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;

import static br.com.projetoadv.cliente.Vinculos.texto;
import static br.com.projetoadv.config.Erro.*;

/** Tarefas (quadro Kanban): demandas com prazos, envolvidos, subtarefas, comentarios e anexos. */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/tarefas")
public class TarefaController {

    public record TarefaRequest(
            @NotBlank(message = "Informe o que precisa ser feito") @Size(max = 200) String titulo,
            @Size(max = 4000) String descricao,
            @NotNull(message = "Informe o responsável") Long atribuidoAId,
            List<Long> participantesIds,
            LocalDate dataInicio,
            LocalDate prazo,
            LocalDate prazoFatal,
            Tarefa.Prioridade prioridade,
            @Size(max = 80) String modelo,
            Long clienteId,
            Long processoId,
            /** Subtarefas iniciais (so na criacao, ex.: vindas do modelo). */
            List<@Size(max = 200) String> subtarefas) {}

    public record StatusRequest(@NotNull(message = "Informe o status") Tarefa.Status status) {}

    public record TarefaDetalhe(TarefaDto tarefa, List<TarefaItensController.SubtarefaDto> subtarefas,
                                List<TarefaItensController.ComentarioDto> comentarios,
                                List<TarefaItensController.AnexoDto> anexos, boolean podeExcluir) {}

    private final TarefaRepository tarefas;
    private final SubTarefaRepository subtarefas;
    private final TarefaComentarioRepository comentarios;
    private final TarefaAnexoRepository anexos;
    private final PublicacaoRepository publicacoes;
    private final UsuarioRepository usuarios;
    private final Vinculos vinculos;
    private final TarefaService servico;
    private final Armazenamento armazenamento;

    /** Modelos de tarefa da advocacia. */
    @GetMapping("/modelos")
    public List<TarefaModelos.Modelo> modelos() {
        return TarefaModelos.TODOS;
    }

    /**
     * ?cliente=5 ou ?processo=9: todas as tarefas daquele cliente/processo.
     * Sem filtro (quadro): tarefas em aberto + concluidas nos ultimos 30 dias (?historico=true traz todas).
     */
    @GetMapping
    @Transactional(readOnly = true)
    public List<TarefaDto> listar(@RequestParam(required = false) Long cliente,
                                  @RequestParam(required = false) Long processo,
                                  @RequestParam(defaultValue = "false") boolean historico) {
        List<Tarefa> lista;
        if (cliente != null) lista = tarefas.findByClienteIdOrderByStatusAscPrazoAsc(cliente);
        else if (processo != null) lista = tarefas.findByProcessoIdOrderByStatusAscPrazoAsc(processo);
        else {
            var corte = LocalDateTime.now().minusDays(30);
            lista = tarefas.findAll().stream()
                    .filter(t -> historico || t.getStatus() != Tarefa.Status.CONCLUIDA
                            || (t.getConcluidaEm() != null && t.getConcluidaEm().isAfter(corte)))
                    .toList();
        }
        return servico.dtos(lista);
    }

    /**
     * Tarefas que aparecem na agenda: prazo final ou fatal entre ?de e ?ate.
     * ?responsavel=ID filtra pelas tarefas em que a pessoa e responsavel ou envolvida.
     */
    @GetMapping("/agenda")
    @Transactional(readOnly = true)
    public List<TarefaDto> daAgenda(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
                                    @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
                                    @RequestParam(required = false) Long responsavel) {
        if (ate.isBefore(de)) throw invalido("Período inválido.");
        if (de.plusDays(62).isBefore(ate)) throw invalido("Período muito longo.");
        var lista = tarefas.comPrazoEntre(de, ate).stream()
                .filter(t -> responsavel == null
                        || (t.getAtribuidoA() != null && responsavel.equals(t.getAtribuidoA().getId()))
                        || t.getParticipantes().stream().anyMatch(u -> responsavel.equals(u.getId())))
                .toList();
        return servico.dtos(lista);
    }

    @GetMapping("/{id:\\d+}")
    @Transactional(readOnly = true)
    public TarefaDetalhe detalhe(@PathVariable Long id, Usuario eu) {
        return detalheDe(encontrar(id), eu);
    }

    @PostMapping
    @Transactional
    public TarefaDetalhe criar(@Valid @RequestBody TarefaRequest req, Usuario eu) {
        var t = new Tarefa(req.titulo().trim(), eu, null, null, Tarefa.Prioridade.MEDIA);
        aplicar(t, req);
        tarefas.save(t);
        if (req.subtarefas() != null) {
            int ordem = 0;
            for (String s : req.subtarefas()) {
                if (texto(s) != null) subtarefas.save(new SubTarefa(t, s.trim(), ++ordem));
            }
        }
        return detalheDe(t, eu);
    }

    @PutMapping("/{id:\\d+}")
    @Transactional
    public TarefaDto atualizar(@PathVariable Long id, @Valid @RequestBody TarefaRequest req) {
        var t = encontrar(id);
        aplicar(t, req);
        return servico.dto(t);
    }

    @PatchMapping("/{id:\\d+}/status")
    @Transactional
    public TarefaDto status(@PathVariable Long id, @Valid @RequestBody StatusRequest req) {
        var t = encontrar(id);
        t.mudarStatus(req.status());
        return servico.dto(t);
    }

    /** Quem criou, o responsavel ou um gestor. Apaga subtarefas, comentarios e anexos (inclusive do disco). */
    @DeleteMapping("/{id:\\d+}")
    @Transactional
    public ResponseEntity<Void> excluir(@PathVariable Long id, Usuario eu) {
        var t = encontrar(id);
        if (!podeExcluir(t, eu)) {
            throw proibido("Só quem criou a tarefa, o responsável ou um gestor pode excluí-la.");
        }
        var arquivos = anexos.findByTarefaIdOrderByEnviadoEmDesc(id);
        anexos.deleteAll(arquivos);
        subtarefas.deleteByTarefaId(id);
        comentarios.deleteByTarefaId(id);
        publicacoes.desvincularTarefa(id);
        tarefas.delete(t);
        tarefas.flush();
        arquivos.forEach(a -> armazenamento.apagar(a.getNomeArmazenado()));
        return ResponseEntity.noContent().build();
    }

    // ------------------------------------------------------------------

    TarefaDetalhe detalheDe(Tarefa t, Usuario eu) {
        Long id = t.getId();
        return new TarefaDetalhe(
                servico.dto(t),
                subtarefas.findByTarefaIdOrderByOrdemAscIdAsc(id).stream().map(TarefaItensController.SubtarefaDto::de).toList(),
                comentarios.findByTarefaIdOrderByCriadoEmAscIdAsc(id).stream().map(c -> TarefaItensController.ComentarioDto.de(c, eu)).toList(),
                anexos.findByTarefaIdOrderByEnviadoEmDesc(id).stream().map(TarefaItensController.AnexoDto::de).toList(),
                podeExcluir(t, eu));
    }

    private static boolean podeExcluir(Tarefa t, Usuario eu) {
        if (eu == null) return false;
        return eu.isGestor() || eu.getId().equals(t.getAtribuidoA().getId())
                || (t.getCriadoPor() != null && eu.getId().equals(t.getCriadoPor().getId()));
    }

    private void aplicar(Tarefa t, TarefaRequest r) {
        var responsavel = vinculos.usuarioOpcional(r.atribuidoAId(), "Colaborador não encontrado.");
        if (!responsavel.isAtivo() && (t.getAtribuidoA() == null || !t.getAtribuidoA().getId().equals(responsavel.getId()))) {
            throw invalido("Este colaborador está inativo.");
        }
        // Datas: inicio <= prazo final <= prazo fatal
        if (r.dataInicio() != null && r.prazo() != null && r.prazo().isBefore(r.dataInicio())) {
            throw invalido("O prazo final não pode ser antes da data de início.");
        }
        if (r.dataInicio() != null && r.prazoFatal() != null && r.prazoFatal().isBefore(r.dataInicio())) {
            throw invalido("O prazo fatal não pode ser antes da data de início.");
        }
        if (r.prazo() != null && r.prazoFatal() != null && r.prazo().isAfter(r.prazoFatal())) {
            throw invalido("O prazo final não pode passar do prazo fatal.");
        }

        var cliente = vinculos.clienteOpcional(r.clienteId());
        var processo = vinculos.processoDoCliente(r.processoId(), cliente);
        if (processo != null && cliente == null) cliente = processo.getCliente();

        t.setTitulo(r.titulo().trim());
        t.setDescricao(texto(r.descricao()));
        t.setAtribuidoA(responsavel);
        t.setDataInicio(r.dataInicio());
        t.setPrazo(r.prazo());
        t.setPrazoFatal(r.prazoFatal());
        t.setPrioridade(r.prioridade() == null ? Tarefa.Prioridade.MEDIA : r.prioridade());
        t.setModelo(texto(r.modelo()));
        t.setCliente(cliente);
        t.setProcesso(processo);

        t.getParticipantes().clear();
        if (r.participantesIds() != null) {
            for (Long pid : r.participantesIds()) {
                if (pid == null || pid.equals(responsavel.getId())) continue; // responsavel ja esta envolvido
                t.getParticipantes().add(usuarios.findById(pid)
                        .orElseThrow(() -> invalido("Colaborador envolvido não encontrado.")));
            }
        }
    }

    Tarefa encontrar(Long id) {
        return tarefas.findById(id)
                .orElseThrow(() -> naoEncontrado("Tarefa não encontrada."));
    }
}
