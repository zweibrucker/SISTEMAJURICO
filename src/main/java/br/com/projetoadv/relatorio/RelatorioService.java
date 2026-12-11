package br.com.projetoadv.relatorio;

import br.com.projetoadv.model.Lancamento;
import br.com.projetoadv.model.Processo;
import br.com.projetoadv.model.Tarefa;
import br.com.projetoadv.model.Usuario;
import br.com.projetoadv.repository.LancamentoRepository;
import br.com.projetoadv.repository.ProcessoRepository;
import br.com.projetoadv.repository.TarefaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import static br.com.projetoadv.relatorio.Relatorio.*;

/** Monta os relatorios (financeiro, tarefas, processos) de um periodo. */
@RequiredArgsConstructor
@Service
@Transactional(readOnly = true)
public class RelatorioService {

    private static final DateTimeFormatter BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final LancamentoRepository lancamentos;
    private final TarefaRepository tarefas;
    private final ProcessoRepository processos;

    static String periodo(LocalDate de, LocalDate ate) {
        return "Período: " + de.format(BR) + " a " + ate.format(BR);
    }

    private static boolean entre(LocalDate d, LocalDate de, LocalDate ate) {
        return d != null && !d.isBefore(de) && !d.isAfter(ate);
    }

    private static String nome(Usuario u) { return u == null ? "Sem responsável" : u.getNome(); }

    /** Nomes com acento (os demais saem do proprio codigo: ATIVO -> "Ativo"). */
    private static final Map<String, String> NOMES = Map.of(
            "HONORARIOS", "Honorários", "SUCUMBENCIA", "Sucumbência", "PERICIA", "Perícia", "MEDIA", "Média");

    static String rotulo(Enum<?> e) {
        String s = e.name().toLowerCase().replace('_', ' ');
        return NOMES.getOrDefault(e.name(), Character.toUpperCase(s.charAt(0)) + s.substring(1));
    }

    // ---------- Financeiro ----------

    /** Valores de um lancamento no periodo: [recebido, aReceber, emAtraso, saidas]. */
    private static BigDecimal[] valores(Lancamento l, LocalDate de, LocalDate ate, LocalDate hoje) {
        var v = zeros();
        if (l.getTipo() == Lancamento.Tipo.SAIDA) {
            if (entre(l.getPagoEm(), de, ate)) v[3] = l.getValor();
        } else if (entre(l.getPagoEm(), de, ate)) {
            v[0] = l.getValor();
        } else if (l.getPagoEm() == null && entre(l.getVencimento(), de, ate)) {
            v[l.getVencimento().isBefore(hoje) ? 2 : 1] = l.getValor();
        }
        return v;
    }

    public Relatorio financeiro(LocalDate de, LocalDate ate) {
        var hoje = LocalDate.now();
        var doPeriodo = lancamentos.findAll().stream()
                .filter(l -> entre(l.getVencimento(), de, ate) || entre(l.getPagoEm(), de, ate))
                .sorted(Comparator.comparing(Lancamento::getVencimento).thenComparing(Lancamento::getId))
                .toList();

        // Soma por cliente (mantendo a ordem alfabetica)
        var porCliente = new TreeMap<String, BigDecimal[]>(String.CASE_INSENSITIVE_ORDER);
        var idCliente = new HashMap<String, Long>();
        var soma = zeros();
        for (var l : doPeriodo) {
            var v = valores(l, de, ate, hoje);
            var acc = porCliente.computeIfAbsent(l.getCliente().getNome(), k -> zeros());
            idCliente.put(l.getCliente().getNome(), l.getCliente().getId());
            for (int i = 0; i < 4; i++) { acc[i] = acc[i].add(v[i]); soma[i] = soma[i].add(v[i]); }
        }

        var linhasCliente = new ArrayList<List<Object>>();
        var links = new ArrayList<String>();
        porCliente.forEach((cliente, v) -> {
            linhasCliente.add(List.of(cliente, v[0], v[1], v[2], v[3], v[0].subtract(v[3])));
            links.add("#/clientes/" + idCliente.get(cliente) + "/financeiro");
        });
        var porClienteTabela = new Tabela("Por cliente",
                List.of(texto("Cliente"), moeda("Recebido"), moeda("A receber"), moeda("Em atraso"), moeda("Saídas pagas"), moeda("Saldo")),
                linhasCliente, List.of("Total", soma[0], soma[1], soma[2], soma[3], soma[0].subtract(soma[3])), links);

        var lista = new Tabela("Lançamentos do período",
                List.of(data("Vencimento"), data("Pago em"), texto("Cliente"), texto("Processo"), texto("Tipo"),
                        texto("Categoria"), texto("Descrição"), moeda("Valor"), texto("Situação")),
                doPeriodo.stream().map(l -> Arrays.<Object>asList(l.getVencimento(), l.getPagoEm(), l.getCliente().getNome(),
                        l.getProcesso() == null ? "" : l.getProcesso().referencia(),
                        l.getTipo() == Lancamento.Tipo.ENTRADA ? "Entrada" : "Saída", rotulo(l.getCategoria()),
                        l.getDescricao(), l.getValor(), rotuloSituacao(l.getSituacao()))).toList(),
                null, doPeriodo.stream().map(l -> "#/clientes/" + l.getCliente().getId() + "/financeiro").toList());

        return new Relatorio("Relatório financeiro", periodo(de, ate), List.of(
                new Indicador("Recebido", soma[0], "MOEDA", "ok"),
                new Indicador("A receber", soma[1], "MOEDA", ""),
                new Indicador("Em atraso", soma[2], "MOEDA", soma[2].signum() > 0 ? "danger" : ""),
                new Indicador("Saídas pagas (despesas e repasses)", soma[3], "MOEDA", ""),
                new Indicador("Saldo (recebido − saídas)", soma[0].subtract(soma[3]), "MOEDA", "")),
                List.of(porClienteTabela, lista));
    }

    private static BigDecimal[] zeros() {
        return new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO};
    }

    private static String rotuloSituacao(String s) {
        return switch (s) { case "PAGO" -> "Pago"; case "ATRASADO" -> "Atrasado"; default -> "Pendente"; };
    }

    // ---------- Tarefas ----------

    /** Prazo que vale para "atrasada" / "no prazo": o fatal; se nao houver, o final. */
    private static LocalDate limite(Tarefa t) {
        return t.getPrazoFatal() != null ? t.getPrazoFatal() : t.getPrazo();
    }

    private static boolean atrasada(Tarefa t, LocalDate hoje) {
        return t.getStatus() != Tarefa.Status.CONCLUIDA && limite(t) != null && limite(t).isBefore(hoje);
    }

    private static boolean noPrazo(Tarefa t) {
        return limite(t) == null || !t.getConcluidaEm().toLocalDate().isAfter(limite(t));
    }

    public Relatorio tarefas(LocalDate de, LocalDate ate) {
        var hoje = LocalDate.now();
        var todas = tarefas.findAll();
        var abertas = todas.stream().filter(t -> t.getStatus() != Tarefa.Status.CONCLUIDA).toList();
        var concluidas = todas.stream().filter(t -> t.getStatus() == Tarefa.Status.CONCLUIDA && t.getConcluidaEm() != null
                && entre(t.getConcluidaEm().toLocalDate(), de, ate)).toList();
        var atrasadas = abertas.stream().filter(t -> atrasada(t, hoje))
                .sorted(Comparator.comparing(RelatorioService::limite)).toList();
        long noPrazo = concluidas.stream().filter(RelatorioService::noPrazo).count();

        Function<Tarefa, String> pessoa = t -> nome(t.getAtribuidoA());
        var pessoas = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        abertas.forEach(t -> pessoas.add(pessoa.apply(t)));
        concluidas.forEach(t -> pessoas.add(pessoa.apply(t)));
        var linhas = pessoas.stream().map(p -> {
            long ab = abertas.stream().filter(t -> pessoa.apply(t).equals(p)).count();
            long at = atrasadas.stream().filter(t -> pessoa.apply(t).equals(p)).count();
            var conc = concluidas.stream().filter(t -> pessoa.apply(t).equals(p)).toList();
            long np = conc.stream().filter(RelatorioService::noPrazo).count();
            return List.<Object>of(p, ab, at, (long) conc.size(), np, conc.size() - np);
        }).toList();

        var porPessoa = new Tabela("Por pessoa",
                List.of(texto("Responsável"), numero("Em aberto"), numero("Atrasadas"), numero("Concluídas no período"),
                        numero("Concluídas no prazo"), numero("Concluídas fora do prazo")),
                linhas, List.of("Total", (long) abertas.size(), (long) atrasadas.size(), (long) concluidas.size(), noPrazo, concluidas.size() - noPrazo), null);

        var listaAtrasadas = new Tabela("Tarefas atrasadas",
                List.of(data("Prazo fatal"), data("Prazo final"), texto("Tarefa"), texto("Responsável"), texto("Cliente"), texto("Prioridade")),
                atrasadas.stream().map(t -> Arrays.<Object>asList(t.getPrazoFatal(), t.getPrazo(), t.getTitulo(), pessoa.apply(t),
                        t.getCliente() == null ? "" : t.getCliente().getNome(), rotulo(t.getPrioridade()))).toList(),
                null, null);

        int pct = concluidas.isEmpty() ? 0 : Math.round(100f * noPrazo / concluidas.size());
        return new Relatorio("Relatório de tarefas", periodo(de, ate), List.of(
                new Indicador("Em aberto (hoje)", (long) abertas.size(), "NUMERO", ""),
                new Indicador("Atrasadas (hoje)", (long) atrasadas.size(), "NUMERO", atrasadas.isEmpty() ? "ok" : "danger"),
                new Indicador("Concluídas no período", (long) concluidas.size(), "NUMERO", ""),
                new Indicador("Concluídas no prazo", pct, "PERCENTUAL", concluidas.isEmpty() ? "" : pct >= 90 ? "ok" : "warn")),
                List.of(porPessoa, listaAtrasadas));
    }

    // ---------- Processos e servicos ----------

    public Relatorio processos(LocalDate de, LocalDate ate) {
        var todos = processos.findAll();
        Predicate<Processo> andamento = p -> Processo.EM_ANDAMENTO.contains(p.getStatus());
        var ativos = todos.stream().filter(andamento)
                .sorted(Comparator.comparing((Processo p) -> p.getProximoPrazo() == null).thenComparing(Processo::getProximoPrazo, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
        long novos = todos.stream().filter(p -> entre(p.getCriadoEm().toLocalDate(), de, ate)).count();
        Function<List<Processo>, BigDecimal> valor = l -> l.stream().map(Processo::getValorCausa).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);

        // Situacoes de servico (aguardando cliente, concluido, cancelado) so aparecem se houver alguma
        var porStatus = Arrays.stream(Processo.Status.values()).map(s -> {
            var l = todos.stream().filter(p -> p.getStatus() == s).toList();
            if (l.isEmpty() && !STATUS_SEMPRE.contains(s)) return null;
            return List.<Object>of(s == Processo.Status.ATIVO ? "Ativo / em andamento" : rotulo(s), (long) l.size(), valor.apply(l));
        }).filter(Objects::nonNull).toList();

        var porTipo = Arrays.stream(Processo.Tipo.values()).map(t -> {
            var l = todos.stream().filter(p -> p.getTipo() == t).toList();
            if (l.isEmpty() && t != Processo.Tipo.JUDICIAL) return null;
            return List.<Object>of(t.rotulo, l.stream().filter(andamento).count(), (long) l.size());
        }).filter(Objects::nonNull).toList();

        Function<Processo, String> area = p -> p.getArea() == null || p.getArea().isBlank() ? "Sem área" : p.getArea();
        var porArea = todos.stream().collect(Collectors.groupingBy(area, () -> new TreeMap<>(String.CASE_INSENSITIVE_ORDER), Collectors.toList()))
                .entrySet().stream().map(e -> List.<Object>of(e.getKey(),
                        e.getValue().stream().filter(andamento).count(), (long) e.getValue().size()))
                .toList();

        var porResponsavel = ativos.stream().collect(Collectors.groupingBy(p -> nome(p.getResponsavel()), () -> new TreeMap<>(String.CASE_INSENSITIVE_ORDER), Collectors.counting()))
                .entrySet().stream().map(e -> List.<Object>of(e.getKey(), e.getValue())).toList();

        var lista = new Tabela("Em andamento",
                List.of(texto("Número / título"), texto("Tipo"), texto("Cliente"), texto("Área"), texto("Responsável"), data("Próximo prazo"), moeda("Valor da causa")),
                ativos.stream().map(p -> Arrays.<Object>asList(p.referencia(), p.getTipo().rotulo, p.getCliente().getNome(), area.apply(p),
                        nome(p.getResponsavel()), p.getProximoPrazo(), p.getValorCausa())).toList(),
                null, ativos.stream().map(p -> "#/processos/" + p.getId()).toList());

        return new Relatorio("Relatório de processos e serviços", periodo(de, ate), List.of(
                new Indicador("Ativos / em andamento", (long) ativos.size(), "NUMERO", ""),
                new Indicador("Suspensos", todos.stream().filter(p -> p.getStatus() == Processo.Status.SUSPENSO).count(), "NUMERO", ""),
                new Indicador("Arquivados, encerrados ou concluídos", todos.stream().filter(p -> p.getStatus() == Processo.Status.ARQUIVADO
                        || p.getStatus() == Processo.Status.ENCERRADO || p.getStatus() == Processo.Status.CONCLUIDO).count(), "NUMERO", ""),
                new Indicador("Novos no período", novos, "NUMERO", ""),
                new Indicador("Valor das causas ativas", valor.apply(ativos), "MOEDA", "")),
                List.of(
                        new Tabela("Por situação", List.of(texto("Situação"), numero("Quantidade"), moeda("Valor das causas")), porStatus,
                                List.of("Total", (long) todos.size(), valor.apply(todos)), null),
                        new Tabela("Por tipo", List.of(texto("Tipo"), numero("Em andamento"), numero("Total")), porTipo, null, null),
                        new Tabela("Por área", List.of(texto("Área"), numero("Em andamento"), numero("Total")), porArea, null, null),
                        new Tabela("Em andamento por responsável", List.of(texto("Responsável"), numero("Quantidade")), porResponsavel, null, null),
                        lista));
    }

    private static final Set<Processo.Status> STATUS_SEMPRE = EnumSet.of(
            Processo.Status.ATIVO, Processo.Status.SUSPENSO, Processo.Status.ARQUIVADO, Processo.Status.ENCERRADO);
}
