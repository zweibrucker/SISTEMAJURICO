package br.com.projetoadv.alerta;

import br.com.projetoadv.model.*;
import br.com.projetoadv.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;

/**
 * Junta num so lugar tudo o que tem prazo no escritorio:
 * prazos de processos, prazos fatal/final de tarefas, atividades da agenda (prazos, audiencias e
 * atividades de dias passados nao concluidas), lancamentos financeiros vencendo ou vencidos e
 * o que chegou dos tribunais e ainda nao foi lido (intimacoes do DJEN e movimentacoes do DataJud).
 */
@RequiredArgsConstructor
@Service
public class AlertaService {

    /** Ate quantos dias para tras as atividades da agenda nao concluidas continuam alertando. */
    static final int DIAS_ATRAS_AGENDA = 30;

    public enum Tipo { PRAZO_PROCESSO, PRAZO_FATAL, PRAZO_FINAL, PRAZO_AGENDA, AUDIENCIA, ATIVIDADE_PENDENTE, RECEBER, PAGAR, INTIMACAO, MOVIMENTACAO }
    public enum Gravidade { VENCIDO, HOJE, PROXIMO }

    /**
     * @param refId     id da tarefa/atividade/processo/cliente (conforme o tipo)
     * @param pessoasIds quem deve ser avisado (vazio = alerta do escritorio, ex.: financeiro sem processo)
     */
    public record Alerta(String chave, Tipo tipo, Gravidade gravidade, LocalDate data, long dias,
                         String titulo, String detalhe, String link, Long refId,
                         List<Long> pessoasIds, String responsavelNome, String clienteNome) {}

    private final ProcessoRepository processos;
    private final TarefaRepository tarefas;
    private final EventoRepository eventos;
    private final LancamentoRepository lancamentos;
    private final PublicacaoRepository publicacoes;
    private final MovimentacaoRepository movimentacoes;

    /** Alertas vencidos e os que vencem nos proximos {@code dias} dias, do mais antigo ao mais distante. */
    @Transactional(readOnly = true)
    public List<Alerta> listar(int dias) {
        LocalDate hoje = LocalDate.now();
        LocalDate limite = hoje.plusDays(dias);
        var lista = new ArrayList<Alerta>();

        // Processos ativos com proximo prazo
        for (Processo p : processos.findByStatusInAndProximoPrazoLessThanEqualOrderByProximoPrazoAsc(Processo.EM_ANDAMENTO, limite)) {
            lista.add(novo("P" + p.getId(), Tipo.PRAZO_PROCESSO, p.getProximoPrazo(), hoje,
                    p.getDescricaoPrazo() != null ? p.getDescricaoPrazo() : (p.isJudicial() ? "Prazo do processo" : "Prazo de entrega"),
                    p.referenciaComTipo(), "#/processos/" + p.getId(), p.getId(),
                    ids(p.getResponsavel()), nome(p.getResponsavel()), p.getCliente().getNome()));
        }

        // Tarefas em aberto: prazo fatal (principal) e prazo final atrasado/de hoje
        for (Tarefa t : tarefas.findAll()) {
            if (t.getStatus() == Tarefa.Status.CONCLUIDA) continue;
            var pessoas = new ArrayList<Long>(ids(t.getAtribuidoA()));
            t.getParticipantes().forEach(u -> { if (!pessoas.contains(u.getId())) pessoas.add(u.getId()); });
            String cliente = t.getCliente() == null ? null : t.getCliente().getNome();
            String detalhe = t.getProcesso() != null ? t.getProcesso().referenciaComTipo() : (t.getModelo() != null && !t.getModelo().equalsIgnoreCase(t.getTitulo()) ? t.getModelo() : null);
            boolean fatalVencido = t.getPrazoFatal() != null && t.getPrazoFatal().isBefore(hoje);

            if (t.getPrazoFatal() != null && !t.getPrazoFatal().isAfter(limite)) {
                lista.add(novo("TF" + t.getId(), Tipo.PRAZO_FATAL, t.getPrazoFatal(), hoje, t.getTitulo(), detalhe,
                        "#/tarefas", t.getId(), pessoas, nome(t.getAtribuidoA()), cliente));
            }
            if (t.getPrazo() != null && !fatalVencido && !t.getPrazo().equals(t.getPrazoFatal())) {
                // Com prazo fatal, o final so alerta quando ja chegou; sem fatal, ele e o prazo principal
                boolean alerta = t.getPrazoFatal() == null ? !t.getPrazo().isAfter(limite) : !t.getPrazo().isAfter(hoje);
                if (alerta) {
                    lista.add(novo("TP" + t.getId(), Tipo.PRAZO_FINAL, t.getPrazo(), hoje, t.getTitulo(), detalhe,
                            "#/tarefas", t.getId(), pessoas, nome(t.getAtribuidoA()), cliente));
                }
            }
        }

        // Agenda: prazos e audiencias que se aproximam, e atividades de dias passados nao concluidas
        for (Evento e : eventos.findByInicioGreaterThanEqualAndInicioLessThanOrderByInicioAsc(
                hoje.minusDays(DIAS_ATRAS_AGENDA).atStartOfDay(), limite.plusDays(1).atStartOfDay())) {
            if (e.isConcluido()) continue;
            LocalDate dia = e.getInicio().toLocalDate();
            Tipo tipo;
            if (e.getTipo() == Evento.Tipo.PRAZO) tipo = Tipo.PRAZO_AGENDA;
            else if (dia.isBefore(hoje)) tipo = Tipo.ATIVIDADE_PENDENTE;
            else if (e.getTipo() == Evento.Tipo.AUDIENCIA) tipo = Tipo.AUDIENCIA;
            else continue; // reunioes/diligencias futuras ja estao na agenda; nao sao alerta
            var cliente = e.getCliente() != null ? e.getCliente() : (e.getProcesso() == null ? null : e.getProcesso().getCliente());
            String hora = e.getInicio().toLocalTime().toString();
            String detalhe = (e.getProcesso() != null ? e.getProcesso().referenciaComTipo() + " · " : "") + "às " + hora
                    + (e.getLocal() != null ? " · " + e.getLocal() : "");
            lista.add(novo("E" + e.getId(), tipo, dia, hoje, e.getTitulo(), detalhe, "#/agenda", e.getId(),
                    ids(e.getResponsavel()), nome(e.getResponsavel()), cliente == null ? null : cliente.getNome()));
        }

        // Financeiro: a receber e a pagar ainda nao quitados
        var moeda = NumberFormat.getCurrencyInstance(Locale.of("pt", "BR"));
        for (Lancamento l : lancamentos.findAll()) {
            if (l.getPagoEm() != null || l.getVencimento() == null || l.getVencimento().isAfter(limite)) continue;
            Usuario resp = l.getProcesso() == null ? null : l.getProcesso().getResponsavel();
            Tipo tipo = l.getTipo() == Lancamento.Tipo.ENTRADA ? Tipo.RECEBER : Tipo.PAGAR;
            lista.add(novo("L" + l.getId(), tipo, l.getVencimento(), hoje, l.getDescricao(),
                    moeda.format(l.getValor()), "#/clientes/" + l.getCliente().getId() + "/financeiro", l.getCliente().getId(),
                    ids(resp), nome(resp), l.getCliente().getNome()));
        }

        // Tribunais: intimacoes e movimentacoes ainda nao lidas aparecem como "hoje" ate alguem ler
        for (Publicacao p : publicacoes.findByLidaFalseOrderByDataDesc()) {
            var proc = p.getProcesso();
            var pessoas = new ArrayList<Long>(ids(p.getAdvogado()));
            if (proc != null) ids(proc.getResponsavel()).forEach(i -> { if (!pessoas.contains(i)) pessoas.add(i); });
            String detalhe = (p.getNumeroProcesso() != null ? "Proc. " + p.getNumeroProcesso() : "")
                    + (p.getTribunal() != null ? (p.getNumeroProcesso() != null ? " · " : "") + p.getTribunal() : "");
            lista.add(novidade("I" + p.getId(), Tipo.INTIMACAO, p.getData(), hoje, (p.getTipo() != null ? p.getTipo() : "Publicação") + (p.getOrgao() != null ? " · " + p.getOrgao() : ""),
                    detalhe.isEmpty() ? null : detalhe, "#/intimacoes", p.getId(), pessoas, nome(p.getAdvogado()),
                    proc == null ? null : proc.getCliente().getNome()));
        }
        var porProcesso = new LinkedHashMap<Processo, List<Movimentacao>>();
        movimentacoes.findByLidaFalse().forEach(m -> porProcesso.computeIfAbsent(m.getProcesso(), k -> new ArrayList<>()).add(m));
        porProcesso.forEach((proc, movs) -> {
            var ultima = movs.stream().max(Comparator.comparing(Movimentacao::getDataHora)).orElseThrow();
            String titulo = movs.size() == 1 ? ultima.getNome() : movs.size() + " movimentações novas";
            lista.add(novidade("M" + proc.getId(), Tipo.MOVIMENTACAO, ultima.getDataHora().toLocalDate(), hoje, titulo,
                    proc.referenciaComTipo(), "#/processos/" + proc.getId(), proc.getId(),
                    ids(proc.getResponsavel()), nome(proc.getResponsavel()), proc.getCliente().getNome()));
        });

        // Novidades dos tribunais vem depois dos prazos (dentro de "hoje", prazo do dia e mais urgente)
        lista.sort(Comparator.comparing((Alerta a) -> a.tipo() == Tipo.INTIMACAO || a.tipo() == Tipo.MOVIMENTACAO)
                .thenComparing(Alerta::data).thenComparing(a -> a.tipo().ordinal()));
        return lista;
    }

    /**
     * O alerta e "meu" se sou uma das pessoas avisadas. Alertas sem pessoa (do escritorio)
     * sao de gestores e do administrativo.
     */
    public static boolean meu(Alerta a, Usuario u) {
        if (a.pessoasIds().isEmpty()) return u.isGestor() || u.getPerfil() == Usuario.Perfil.ADMIN;
        return a.pessoasIds().contains(u.getId());
    }

    private static Alerta novo(String chave, Tipo tipo, LocalDate data, LocalDate hoje, String titulo, String detalhe,
                               String link, Long refId, List<Long> pessoas, String responsavel, String cliente) {
        long dias = ChronoUnit.DAYS.between(hoje, data);
        Gravidade g = dias < 0 ? Gravidade.VENCIDO : dias == 0 ? Gravidade.HOJE : Gravidade.PROXIMO;
        return new Alerta(chave, tipo, g, data, dias, titulo, detalhe, link, refId, pessoas, responsavel, cliente);
    }

    /** Novidade a ler: fica com gravidade "hoje" qualquer que seja a data, mas mostra a data real. */
    private static Alerta novidade(String chave, Tipo tipo, LocalDate data, LocalDate hoje, String titulo, String detalhe,
                                   String link, Long refId, List<Long> pessoas, String responsavel, String cliente) {
        return new Alerta(chave, tipo, Gravidade.HOJE, data, ChronoUnit.DAYS.between(hoje, data), titulo, detalhe, link, refId,
                pessoas, responsavel, cliente);
    }

    private static List<Long> ids(Usuario u) {
        return u == null ? List.of() : List.of(u.getId());
    }

    private static String nome(Usuario u) {
        return u == null ? null : u.getNome();
    }

    /** Usado pelo dashboard: so os alertas vencidos e de hoje. */
    public static Stream<Alerta> urgentes(List<Alerta> lista) {
        return lista.stream().filter(a -> a.gravidade() != Gravidade.PROXIMO);
    }
}
