package br.com.projetoadv.dashboard;

import br.com.projetoadv.alerta.AlertaService.Alerta;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Tudo o que a tela inicial precisa, em uma unica resposta. */
public record DashboardDto(
        Totais totais,
        List<EventoResumo> agenda,
        List<TarefaHoje> tarefasHoje,
        /** Primeiros alertas (vencidos e proximos 7 dias); o total fica em totalAlertas. */
        List<Alerta> alertas,
        long totalAlertas,
        List<TarefaResumo> tarefas) {

    /** alertasUrgentes = alertas vencidos ou de hoje. */
    /** processosAtivos = judiciais ativos; servicosAndamento = analises, revisoes etc. em andamento ou aguardando o cliente. */
    public record Totais(long clientes, long processosAtivos, long servicosAndamento, long tarefasAbertas, long alertasUrgentes, long eventosHoje) {}

    public record EventoResumo(Long id, String titulo, String tipo, LocalDateTime inicio, LocalDateTime fim,
                               String local, String responsavel, String cliente, boolean concluido) {}

    /** Tarefa com prazo vencendo hoje. tipoPrazo: FATAL ou FINAL. */
    public record TarefaHoje(Long id, String titulo, String tipoPrazo, String responsavel, String cliente, boolean concluida) {}

    public record TarefaResumo(Long id, String titulo, String atribuidoA, String criadoPor,
                               LocalDate prazo, LocalDate prazoFatal, String prioridade, String status) {}
}
