package br.com.projetoadv.tarefa;

import br.com.projetoadv.model.Tarefa;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Tarefa como o frontend recebe (cartao do Kanban). Montar dentro de uma transacao via TarefaService. */
public record TarefaDto(
        Long id, String titulo, String descricao, String status, String prioridade, String modelo,
        LocalDate dataInicio, LocalDate prazo, LocalDate prazoFatal,
        Long atribuidoAId, String atribuidoANome, Long criadoPorId, String criadoPorNome,
        List<Pessoa> participantes,
        Long processoId, String processoNumero, Long clienteId, String clienteNome,
        LocalDateTime criadaEm, LocalDateTime concluidaEm,
        long subtarefasTotal, long subtarefasFeitas, long comentarios, long anexos) {

    public record Pessoa(Long id, String nome) {}

    /** Quantidades exibidas no cartao. */
    public record Contagem(long subtarefas, long subtarefasFeitas, long comentarios, long anexos) {
        static final Contagem ZERO = new Contagem(0, 0, 0, 0);
    }

    static TarefaDto de(Tarefa t, Contagem n) {
        var a = t.getAtribuidoA();
        var c = t.getCriadoPor();
        var p = t.getProcesso();
        var cli = t.getCliente() != null ? t.getCliente() : (p == null ? null : p.getCliente());
        return new TarefaDto(
                t.getId(), t.getTitulo(), t.getDescricao(), t.getStatus().name(), t.getPrioridade().name(), t.getModelo(),
                t.getDataInicio(), t.getPrazo(), t.getPrazoFatal(),
                a.getId(), a.getNome(), c == null ? null : c.getId(), c == null ? null : c.getNome(),
                t.getParticipantes().stream().map(u -> new Pessoa(u.getId(), u.getNome()))
                        .sorted((x, y) -> x.nome().compareToIgnoreCase(y.nome())).toList(),
                p == null ? null : p.getId(), p == null ? null : p.referenciaComTipo(),
                cli == null ? null : cli.getId(), cli == null ? null : cli.getNome(),
                t.getCriadaEm(), t.getConcluidaEm(),
                n.subtarefas(), n.subtarefasFeitas(), n.comentarios(), n.anexos());
    }
}
