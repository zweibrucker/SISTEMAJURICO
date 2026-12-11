package br.com.projetoadv.relatorio;

import br.com.projetoadv.TesteApi;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipInputStream;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Relatorios num periodo antigo (marco/2020), para nao misturar com dados de outros testes. */
class RelatorioApiTest extends TesteApi {

    private static final String PERIODO = "?de=2020-03-01&ate=2020-03-31";
    private static boolean criado;

    @BeforeEach
    void dados() throws Exception {
        if (criado) return;
        criado = true;
        String resp = como(GESTORA, post("/api/clientes", "{\"nome\":\"Cliente Relatorio\",\"tipo\":\"PF\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long c = ((Number) JsonPath.read(resp, "$.id")).longValue();
        String url = "/api/clientes/" + c + "/lancamentos";
        lancar(url, "ENTRADA", "HONORARIOS", "1000.00", "2020-03-10", "2020-03-10");
        lancar(url, "ENTRADA", "HONORARIOS", "500.00", "2020-03-20", null);
        lancar(url, "SAIDA", "CUSTAS", "200.00", "2020-03-15", "2020-03-15");
        lancar(url, "ENTRADA", "HONORARIOS", "300.00", "2020-04-05", null); // fora do periodo
    }

    private void lancar(String url, String tipo, String cat, String valor, String venc, String pago) throws Exception {
        como(GESTORA, post(url, "{\"tipo\":\"%s\",\"categoria\":\"%s\",\"descricao\":\"Teste\",\"valor\":%s,\"vencimento\":\"%s\",\"pagoEm\":%s}"
                .formatted(tipo, cat, valor, venc, pago == null ? "null" : "\"" + pago + "\""))).andExpect(status().isOk());
    }

    @Test
    void financeiroDoPeriodo() throws Exception {
        como(COLABORADORA, get("/api/relatorios/financeiro" + PERIODO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.indicadores[0].valor").value(1000.0))  // recebido
                .andExpect(jsonPath("$.indicadores[1].valor").value(0))       // a receber
                .andExpect(jsonPath("$.indicadores[2].valor").value(500.0))   // em atraso
                .andExpect(jsonPath("$.indicadores[3].valor").value(200.0))   // saidas
                .andExpect(jsonPath("$.indicadores[4].valor").value(800.0))   // saldo
                .andExpect(jsonPath("$.tabelas[0].linhas[0][0]").value("Cliente Relatorio"))
                .andExpect(jsonPath("$.tabelas[1].linhas.length()").value(3));
    }

    @Test
    void tarefasEProcessosRespondem() throws Exception {
        como(COLABORADORA, get("/api/relatorios/tarefas" + PERIODO)).andExpect(status().isOk())
                .andExpect(jsonPath("$.tabelas[*].titulo").value(contains("Por pessoa", "Tarefas atrasadas")));
        como(COLABORADORA, get("/api/relatorios/processos" + PERIODO)).andExpect(status().isOk())
                // Uma linha por situacao do processo judicial; as de servico so aparecem quando existem
                .andExpect(jsonPath("$.tabelas[0].linhas[*][0]").value(hasItems("Ativo / em andamento", "Suspenso", "Arquivado", "Encerrado")))
                .andExpect(jsonPath("$.tabelas[1].titulo").value("Por tipo"));
    }

    @Test
    void periodoInvalidoETipoInexistente() throws Exception {
        como(COLABORADORA, get("/api/relatorios/financeiro?de=2020-03-31&ate=2020-03-01")).andExpect(status().isBadRequest());
        como(COLABORADORA, get("/api/relatorios/xpto" + PERIODO)).andExpect(status().isNotFound());
    }

    @Test
    void excelEUmXlsxValido() throws Exception {
        byte[] xlsx = como(COLABORADORA, get("/api/relatorios/financeiro/excel" + PERIODO))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("relatorio-financeiro-2020-03-01-a-2020-03-31.xlsx")))
                .andReturn().getResponse().getContentAsByteArray();
        Map<String, String> partes = new HashMap<>();
        try (var zip = new ZipInputStream(new ByteArrayInputStream(xlsx))) {
            for (var e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) partes.put(e.getName(), new String(zip.readAllBytes(), StandardCharsets.UTF_8));
        }
        assertTrue(partes.containsKey("[Content_Types].xml"));
        assertTrue(partes.get("xl/workbook.xml").contains("name=\"Por cliente\""));
        assertTrue(partes.get("xl/worksheets/sheet1.xml").contains("Recebido"));
        assertTrue(partes.get("xl/worksheets/sheet2.xml").contains("Cliente Relatorio"));
        assertTrue(partes.get("xl/worksheets/sheet2.xml").contains("<v>1000.00</v>"));
    }
}
