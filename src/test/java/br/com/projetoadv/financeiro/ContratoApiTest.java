package br.com.projetoadv.financeiro;

import br.com.projetoadv.TesteApi;
import br.com.projetoadv.biblioteca.BibliotecaApiTest;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Contratos de honorarios: parcelas no financeiro, exito, exclusao e recibo pela biblioteca. */
class ContratoApiTest extends TesteApi {

    private static final String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";

    @Test
    void fixoParceladoCriaAsParcelasComOsCentavosNaUltima() throws Exception {
        long c = novoCliente("Cliente Contrato Fixo");
        long contrato = id(como(GESTORA, post("/api/clientes/" + c + "/contratos",
                "{\"tipo\":\"FIXO\",\"descricao\":\"Ação de cobrança\",\"valor\":1000,\"parcelas\":3,"
                        + "\"primeiroVencimento\":\"2030-01-31\",\"percentualExito\":20}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1000.00))
                .andExpect(jsonPath("$.lancamentos").value(3))
                .andExpect(jsonPath("$.aReceber").value(1000.00)), "$.id");

        como(GESTORA, get("/api/clientes/" + c + "/financeiro"))
                .andExpect(jsonPath("$.lancamentos[*].valor", contains(333.33, 333.33, 333.34)))
                .andExpect(jsonPath("$.lancamentos[*].vencimento", contains("2030-01-31", "2030-02-28", "2030-03-31")))
                .andExpect(jsonPath("$.lancamentos[0].descricao").value("Honorários: Ação de cobrança (parcela 1/3)"))
                .andExpect(jsonPath("$.lancamentos[*].contratoId", everyItem(is((int) contrato))));

        // Exito: 20% de R$ 50.000,00
        como(GESTORA, post("/api/clientes/" + c + "/contratos/" + contrato + "/exito",
                "{\"valorObtido\":50000,\"vencimento\":\"2030-06-01\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(11000.00))
                .andExpect(jsonPath("$.exitoLancado").value(true));
    }

    @Test
    void mensalESoExitoValidam() throws Exception {
        long c = novoCliente("Cliente Contrato Mensal");
        como(GESTORA, post("/api/clientes/" + c + "/contratos",
                "{\"tipo\":\"MENSAL\",\"descricao\":\"Assessoria\",\"valor\":500,\"parcelas\":12,\"primeiroVencimento\":\"2030-01-10\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(6000.00));
        como(GESTORA, post("/api/clientes/" + c + "/contratos", "{\"tipo\":\"EXITO\",\"descricao\":\"Trabalhista\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.erro").value(containsString("porcentagem")));
        long exito = id(como(GESTORA, post("/api/clientes/" + c + "/contratos",
                "{\"tipo\":\"EXITO\",\"descricao\":\"Trabalhista\",\"percentualExito\":30}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.lancamentos").value(0)), "$.id");
        como(GESTORA, post("/api/clientes/" + c + "/contratos", "{\"tipo\":\"FIXO\",\"descricao\":\"Sem valor\",\"parcelas\":2}"))
                .andExpect(status().isBadRequest());
        como(GESTORA, post("/api/clientes/" + c + "/contratos/" + exito + "/exito", "{\"valorObtido\":0,\"vencimento\":\"2030-01-01\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void excluirTiraAsParcelasAbertasEMantemAsRecebidas() throws Exception {
        long c = novoCliente("Cliente Contrato Excluir");
        long contrato = id(como(GESTORA, post("/api/clientes/" + c + "/contratos",
                "{\"tipo\":\"FIXO\",\"descricao\":\"Inventário\",\"valor\":900,\"parcelas\":3,\"primeiroVencimento\":\"2026-01-05\"}")), "$.id");
        long primeira = id(como(GESTORA, get("/api/clientes/" + c + "/financeiro")), "$.lancamentos[0].id");
        como(GESTORA, patch("/api/clientes/" + c + "/lancamentos/" + primeira + "/pagamento", "{\"pagoEm\":\"2026-01-05\"}"))
                .andExpect(status().isOk());
        como(GESTORA, get("/api/clientes/" + c + "/contratos"))
                .andExpect(jsonPath("$[0].recebido").value(300.00)).andExpect(jsonPath("$[0].pagos").value(1));

        como(GESTORA, delete("/api/clientes/" + c + "/contratos/" + contrato)).andExpect(status().isNoContent());
        como(GESTORA, get("/api/clientes/" + c + "/financeiro"))
                .andExpect(jsonPath("$.lancamentos.length()").value(1))
                .andExpect(jsonPath("$.lancamentos[0].id").value((int) primeira))
                .andExpect(jsonPath("$.lancamentos[0].contratoId").doesNotExist());
        como(GESTORA, get("/api/clientes/" + c + "/contratos")).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void reciboPreencheValorPorExtensoEData() throws Exception {
        long c = novoCliente("Cliente Recibo");
        long lanc = id(como(GESTORA, post("/api/clientes/" + c + "/lancamentos",
                "{\"tipo\":\"ENTRADA\",\"categoria\":\"HONORARIOS\",\"descricao\":\"Honorários iniciais\",\"valor\":1500,"
                        + "\"vencimento\":\"2026-03-10\",\"pagoEm\":\"2026-03-12\"}")), "$.id");
        var modelo = new MockMultipartFile("arquivo", "Recibo.docx", DOCX, BibliotecaApiTest.docx(
                "Recebi de {{cliente_nome}} {{recibo_valor}} ({{recibo_valor_extenso}}) referente a {{recibo_referente}} em {{recibo_data}}."));
        long doc = id(como(GESTORA, MockMvcRequestBuilders.multipart("/api/biblioteca").file(modelo).param("categoria", "RECIBO")), "$.id");

        byte[] gerado = como(GESTORA, post("/api/biblioteca/" + doc + "/gerar", "{\"clienteId\":" + c + ",\"lancamentoId\":" + lanc + "}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        String xml = BibliotecaApiTest.documentoXml(gerado);
        assertTrue(xml.contains("Recebi de Cliente Recibo R$ 1.500,00 (mil e quinhentos reais) referente a Honorários iniciais em 12/03/2026."), xml);

        // Lancamento de outro cliente nao serve
        long outro = novoCliente("Outro Cliente Recibo");
        como(GESTORA, post("/api/biblioteca/" + doc + "/gerar", "{\"clienteId\":" + outro + ",\"lancamentoId\":" + lanc + "}"))
                .andExpect(status().isNotFound());
    }
}
