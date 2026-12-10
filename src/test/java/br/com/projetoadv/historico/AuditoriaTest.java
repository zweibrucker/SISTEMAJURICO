package br.com.projetoadv.historico;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class AuditoriaTest {

    @Test
    void descreveSoOQueMudou() {
        String[] campos = {"nome", "valorCausa", "proximoPrazo", "criadoEm", "observacoes"};
        Object[] antes = {"Ana", new BigDecimal("1000.00"), null, "x", "a".repeat(200)};
        Object[] depois = {"Ana", new BigDecimal("1500"), LocalDate.of(2027, 2, 1), "y", "b".repeat(200)};
        assertEquals("valor da causa: 1000 → 1500\npróximo prazo: vazio → 01/02/2027\nobservações alterado",
                Auditoria.diferencas(campos, antes, depois));
    }

    @Test
    void zerosADireitaEBrancosNaoContamComoMudanca() {
        assertEquals("", Auditoria.diferencas(new String[]{"valor", "email"},
                new Object[]{new BigDecimal("10.50"), null}, new Object[]{new BigDecimal("10.5"), " "}));
    }

    @Test
    void senhaNuncaApareceNoHistorico() {
        assertEquals("senha alterada", Auditoria.diferencas(new String[]{"senhaHash"}, new Object[]{"$2a$x"}, new Object[]{"$2a$y"}));
    }

    @Test
    void rotulosDosCampos() {
        assertEquals("data de início", Auditoria.rotulo("dataInicio"));
        assertEquals("parte contrária", Auditoria.rotulo("parteContraria"));
        assertEquals("tipo pessoa", Auditoria.rotulo("tipoPessoa"));
    }
}
