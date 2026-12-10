package br.com.projetoadv.prazo;

import br.com.projetoadv.model.Feriado;
import br.com.projetoadv.repository.ConfiguracaoRepository;
import br.com.projetoadv.repository.FeriadoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.MonthDay;
import java.util.*;

/**
 * Dias uteis para contagem de prazos (CPC, arts. 219 e 224): pula sabados, domingos, feriados
 * nacionais (fixos e moveis), o recesso forense de 20/12 a 20/01 (CPC, art. 220) e os feriados
 * locais / suspensoes cadastrados pelo gestor.
 */
@RequiredArgsConstructor
@Service
public class CalendarioForense {

    public enum Tipo { NACIONAL, RECESSO, LOCAL }

    /** Dia (fora o fim de semana) em que os prazos nao correm. */
    public record DiaNaoUtil(LocalDate data, String descricao, Tipo tipo) {}

    public static final String CHAVE_CARNAVAL = "prazos.carnaval";
    public static final String RECESSO = "Recesso forense (CPC, art. 220)";

    private static final Map<MonthDay, String> FIXOS = Map.of(
            MonthDay.of(1, 1), "Confraternização Universal",
            MonthDay.of(4, 21), "Tiradentes",
            MonthDay.of(5, 1), "Dia do Trabalho",
            MonthDay.of(9, 7), "Independência do Brasil",
            MonthDay.of(10, 12), "Nossa Senhora Aparecida",
            MonthDay.of(11, 2), "Finados",
            MonthDay.of(11, 15), "Proclamação da República",
            MonthDay.of(11, 20), "Dia Nacional de Zumbi e da Consciência Negra",
            MonthDay.of(12, 25), "Natal");

    private final FeriadoRepository feriados;
    private final ConfiguracaoRepository configuracoes;

    /** Carnaval (segunda e terca) conta como dia sem expediente? Padrao: sim. */
    public boolean contaCarnaval() {
        return configuracoes.findById(CHAVE_CARNAVAL).map(c -> !"false".equals(c.getValor())).orElse(true);
    }

    /** Feriados nacionais do ano (fixos + moveis calculados pela Pascoa), em ordem de data. */
    public static SortedMap<LocalDate, String> nacionais(int ano, boolean carnaval) {
        var mapa = new TreeMap<LocalDate, String>();
        FIXOS.forEach((md, nome) -> mapa.put(md.atYear(ano), nome));
        LocalDate pascoa = pascoa(ano);
        if (carnaval) {
            mapa.put(pascoa.minusDays(48), "Carnaval (segunda-feira)");
            mapa.put(pascoa.minusDays(47), "Carnaval (terça-feira)");
        }
        mapa.put(pascoa.minusDays(2), "Sexta-feira Santa");
        mapa.put(pascoa.plusDays(60), "Corpus Christi");
        return mapa;
    }

    /** Domingo de Pascoa (algoritmo de Meeus/Jones/Butcher, calendario gregoriano). */
    static LocalDate pascoa(int ano) {
        int a = ano % 19, b = ano / 100, c = ano % 100, d = b / 4, e = b % 4;
        int f = (b + 8) / 25, g = (b - f + 1) / 3, h = (19 * a + b - d - g + 15) % 30;
        int i = c / 4, k = c % 4, l = (32 + 2 * e + 2 * i - h - k) % 7, m = (a + 11 * h + 22 * l) / 451;
        int mes = (h + l - 7 * m + 114) / 31, dia = (h + l - 7 * m + 114) % 31 + 1;
        return LocalDate.of(ano, mes, dia);
    }

    static boolean recesso(LocalDate d) {
        return (d.getMonthValue() == 12 && d.getDayOfMonth() >= 20) || (d.getMonthValue() == 1 && d.getDayOfMonth() <= 20);
    }

    static boolean fimDeSemana(LocalDate d) {
        return d.getDayOfWeek() == DayOfWeek.SATURDAY || d.getDayOfWeek() == DayOfWeek.SUNDAY;
    }

    /** Fotografia do calendario (feriados locais e opcao do Carnaval lidos uma vez). */
    @Transactional(readOnly = true)
    public Calendario carregar() {
        return new Calendario(feriados.findAll(), contaCarnaval());
    }

    /** Dias sem expediente entre de e ate (inclusive), sem contar fins de semana. */
    public List<DiaNaoUtil> naoUteis(LocalDate de, LocalDate ate) {
        var cal = carregar();
        var lista = new ArrayList<DiaNaoUtil>();
        for (var d = de; !d.isAfter(ate); d = d.plusDays(1)) cal.motivo(d).ifPresent(lista::add);
        return lista;
    }

    /** Soma (ou subtrai, se n negativo) n dias uteis a uma data. O dia de inicio nao conta. */
    public LocalDate somarDiasUteis(LocalDate inicio, int n) {
        return carregar().somar(inicio, n);
    }

    public static final class Calendario {
        private final List<Feriado> locais;
        private final boolean carnaval;
        private final Map<Integer, SortedMap<LocalDate, String>> porAno = new HashMap<>();

        Calendario(List<Feriado> locais, boolean carnaval) {
            this.locais = locais;
            this.carnaval = carnaval;
        }

        /** Por que o dia nao e util (vazio = e util ou e fim de semana). Nacional tem prioridade sobre os demais. */
        public Optional<DiaNaoUtil> motivo(LocalDate d) {
            String nacional = porAno.computeIfAbsent(d.getYear(), ano -> nacionais(ano, carnaval)).get(d);
            if (nacional != null) return Optional.of(new DiaNaoUtil(d, nacional, Tipo.NACIONAL));
            for (Feriado f : locais) {
                if (!d.isBefore(f.getData()) && !d.isAfter(f.fim())) return Optional.of(new DiaNaoUtil(d, f.getDescricao(), Tipo.LOCAL));
            }
            return recesso(d) ? Optional.of(new DiaNaoUtil(d, RECESSO, Tipo.RECESSO)) : Optional.empty();
        }

        public boolean util(LocalDate d) {
            return !fimDeSemana(d) && motivo(d).isEmpty();
        }

        public LocalDate somar(LocalDate inicio, int n) {
            int passo = n < 0 ? -1 : 1;
            var d = inicio;
            for (int faltam = Math.abs(n); faltam > 0; ) {
                d = d.plusDays(passo);
                if (util(d)) faltam--;
            }
            return d;
        }
    }
}
