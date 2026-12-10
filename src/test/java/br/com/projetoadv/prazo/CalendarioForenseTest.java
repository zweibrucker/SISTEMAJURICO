package br.com.projetoadv.prazo;

import br.com.projetoadv.model.Feriado;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Contagem de prazos em dias uteis (sem banco: o calendario recebe os feriados locais prontos). */
class CalendarioForenseTest {

    private static LocalDate d(String iso) { return LocalDate.parse(iso); }

    private static CalendarioForense.Calendario calendario(boolean carnaval, Feriado... locais) {
        return new CalendarioForense.Calendario(List.of(locais), carnaval);
    }

    @Test
    void pascoaDeAnosConhecidos() {
        assertEquals(d("2024-03-31"), CalendarioForense.pascoa(2024));
        assertEquals(d("2026-04-05"), CalendarioForense.pascoa(2026));
        assertEquals(d("2027-03-28"), CalendarioForense.pascoa(2027));
        assertEquals(d("2030-04-21"), CalendarioForense.pascoa(2030));
    }

    @Test
    void feriadosMoveisDe2026() {
        var f = CalendarioForense.nacionais(2026, true);
        assertEquals("Carnaval (segunda-feira)", f.get(d("2026-02-16")));
        assertEquals("Carnaval (terça-feira)", f.get(d("2026-02-17")));
        assertEquals("Sexta-feira Santa", f.get(d("2026-04-03")));
        assertEquals("Corpus Christi", f.get(d("2026-06-04")));
        assertEquals("Dia Nacional de Zumbi e da Consciência Negra", f.get(d("2026-11-20")));
        assertEquals(13, f.size());
        assertEquals(11, CalendarioForense.nacionais(2026, false).size());
    }

    @Test
    void semanaComumPulaSoOFimDeSemana() {
        // sexta 04/12/2026 + 5 dias uteis = sexta 11/12
        assertEquals(d("2026-12-11"), calendario(true).somar(d("2026-12-04"), 5));
    }

    @Test
    void recessoForenseSuspendeAContagem() {
        // terca 15/12/2026: 16, 17, 18 contam; 19/12 a 20/01 nao; volta em 21/01/2027
        assertEquals(d("2026-12-18"), calendario(true).somar(d("2026-12-15"), 3));
        assertEquals(d("2027-01-21"), calendario(true).somar(d("2026-12-15"), 4));
        assertEquals(d("2027-02-05"), calendario(true).somar(d("2026-12-15"), 15));
    }

    @Test
    void contarParaTrasTambemPulaORecesso() {
        assertEquals(d("2027-01-21"), calendario(true).somar(d("2027-01-22"), -1));
        assertEquals(d("2026-12-18"), calendario(true).somar(d("2027-01-22"), -2));
    }

    @Test
    void carnavalPodeSerDesligado() {
        // quarta 03/02/2027 + 3: 04, 05, (08 e 09 Carnaval), 10; sem Carnaval: 04, 05, 08
        assertEquals(d("2027-02-10"), calendario(true).somar(d("2027-02-03"), 3));
        assertEquals(d("2027-02-08"), calendario(false).somar(d("2027-02-03"), 3));
    }

    @Test
    void feriadoLocalEPeriodoDeSuspensao() {
        var aniversario = new Feriado();
        aniversario.setData(d("2026-03-10"));
        aniversario.setDescricao("Aniversário da cidade");
        var suspensao = new Feriado();
        suspensao.setData(d("2026-03-16"));
        suspensao.setAte(d("2026-03-18"));
        suspensao.setDescricao("Suspensão do PJe");
        var cal = calendario(true, aniversario, suspensao);

        // segunda 09/03 + 1 = quarta 11/03 (10/03 e feriado local)
        assertEquals(d("2026-03-11"), cal.somar(d("2026-03-09"), 1));
        // sexta 13/03 + 1 = quinta 19/03 (16 a 18 suspensos)
        assertEquals(d("2026-03-19"), cal.somar(d("2026-03-13"), 1));
        assertEquals(CalendarioForense.Tipo.LOCAL, cal.motivo(d("2026-03-17")).orElseThrow().tipo());
    }

    @Test
    void feriadoNacionalTemPrioridadeSobreORecesso() {
        var natal = calendario(true).motivo(d("2026-12-25")).orElseThrow();
        assertEquals("Natal", natal.descricao());
        assertEquals(CalendarioForense.Tipo.RECESSO, calendario(true).motivo(d("2026-12-22")).orElseThrow().tipo());
        assertTrue(calendario(true).motivo(d("2026-12-20")).isPresent()); // domingo ja no recesso: aparece como recesso
        assertTrue(calendario(true).motivo(d("2026-12-19")).isEmpty()); // sabado antes do recesso: so fim de semana
        assertTrue(calendario(true).util(d("2026-12-18")));
    }
}
