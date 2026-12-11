package br.com.projetoadv.dashboard;

import br.com.projetoadv.alerta.AlertaService;
import br.com.projetoadv.dashboard.DashboardDto.*;
import br.com.projetoadv.model.*;
import br.com.projetoadv.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
@Service
public class DashboardService {

    /** Janela (dias) dos alertas mostrados no dashboard. */
    public static final int DIAS_ALERTA = 7;
    /** Quantos alertas o card do dashboard mostra (o resto fica na aba Alertas). */
    private static final int MAX_ALERTAS = 6;

    private final ClienteRepository clientes;
    private final ProcessoRepository processos;
    private final EventoRepository eventos;
    private final TarefaRepository tarefas;
    private final AlertaService alertas;

    @Transactional(readOnly = true)
    public DashboardDto montar() {
        LocalDate hoje = LocalDate.now();

        // Agenda do dashboard: somente o dia de hoje
        List<EventoResumo> agenda = eventos
                .findByInicioGreaterThanEqualAndInicioLessThanOrderByInicioAsc(
                        hoje.atStartOfDay(), hoje.plusDays(1).atStartOfDay())
                .stream()
                .map(e -> {
                    var cliente = e.getCliente() != null ? e.getCliente()
                            : (e.getProcesso() == null ? null : e.getProcesso().getCliente());
                    return new EventoResumo(e.getId(), e.getTitulo(), e.getTipo().name(), e.getInicio(), e.getFim(),
                            e.getLocal(), nome(e.getResponsavel()), cliente == null ? null : cliente.getNome(),
                            e.isConcluido());
                })
                .toList();

        // Tarefas cujo prazo fatal ou final vence hoje (o fatal tem prioridade se forem no mesmo dia)
        List<TarefaHoje> tarefasHoje = tarefas.comPrazoEntre(hoje, hoje).stream()
                .map(t -> new TarefaHoje(t.getId(), t.getTitulo(), hoje.equals(t.getPrazoFatal()) ? "FATAL" : "FINAL",
                        nome(t.getAtribuidoA()), t.getCliente() == null ? null : t.getCliente().getNome(),
                        t.getStatus() == Tarefa.Status.CONCLUIDA))
                .sorted(Comparator.comparing(TarefaHoje::concluida).thenComparing(t -> !"FATAL".equals(t.tipoPrazo())))
                .toList();

        // Alertas: vencidos e proximos 7 dias (mesma regra da aba Alertas)
        var todosAlertas = alertas.listar(DIAS_ALERTA);
        long urgentes = AlertaService.urgentes(todosAlertas).count();

        List<TarefaResumo> listaTarefas = tarefas.findTop8ByStatusNotOrderByPrazoAsc(Tarefa.Status.CONCLUIDA)
                .stream()
                .map(t -> new TarefaResumo(t.getId(), t.getTitulo(), nome(t.getAtribuidoA()), nome(t.getCriadoPor()),
                        t.getPrazo(), t.getPrazoFatal(), t.getPrioridade().name(), t.getStatus().name()))
                .toList();

        Totais totais = new Totais(
                clientes.count(),
                processos.countByTipoAndStatusIn(Processo.Tipo.JUDICIAL, List.of(Processo.Status.ATIVO)),
                processos.countByTipoNotAndStatusIn(Processo.Tipo.JUDICIAL, Processo.EM_ANDAMENTO),
                tarefas.countByStatusNot(Tarefa.Status.CONCLUIDA),
                urgentes,
                agenda.size());

        return new DashboardDto(totais, agenda, tarefasHoje,
                todosAlertas.stream().limit(MAX_ALERTAS).toList(), todosAlertas.size(), listaTarefas);
    }

    private static String nome(Usuario u) {
        return u == null ? null : u.getNome();
    }
}
