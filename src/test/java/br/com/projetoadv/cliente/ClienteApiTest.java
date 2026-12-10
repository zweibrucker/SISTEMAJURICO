package br.com.projetoadv.cliente;

import br.com.projetoadv.TesteApi;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ClienteApiTest extends TesteApi {

    @Test
    void validaDocumentoEEmail() throws Exception {
        como(GESTORA, post("/api/clientes", "{\"nome\":\"X\",\"tipo\":\"PF\",\"documento\":\"111.111.111-11\"}")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erro").value(containsString("CPF")));
        como(GESTORA, post("/api/clientes", "{\"nome\":\"X\",\"tipo\":\"PJ\",\"documento\":\"11.111.111/1111-11\"}")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erro").value(containsString("CNPJ")));
        como(GESTORA, post("/api/clientes", "{\"nome\":\"X\",\"tipo\":\"PF\",\"email\":\"nao-e-email\"}")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erro").value("E-mail inválido"));
        como(GESTORA, post("/api/clientes", "{\"nome\":\"  \",\"tipo\":\"PF\"}")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erro").value("Informe o nome do cliente"));
    }

    @Test
    void buscaIgnoraAcentos() throws Exception {
        novoCliente("Estêvão Gonçalves");
        como(COLABORADORA, get("/api/clientes/busca?q=estevao")).andExpect(jsonPath("$[*].nome").value(hasItem("Estêvão Gonçalves")));
    }

    @Test
    void processoComNumeroUnico() throws Exception {
        long c = novoCliente("Cliente Numero");
        String json = "{\"numero\":\"0005555-11.2026.8.26.0100\",\"clienteId\":" + c + "}";
        como(GESTORA, post("/api/processos", json)).andExpect(status().isOk());
        como(GESTORA, post("/api/processos", json)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erro").value(containsString("Já existe")));
    }

    @Test
    void exclusaoDeClienteEProcesso() throws Exception {
        long c = novoCliente("Cliente Exclusao");
        long p = id(como(GESTORA, post("/api/processos", "{\"numero\":\"0006666-11.2026.8.26.0100\",\"clienteId\":" + c + "}")), "$.id");

        // So o gestor exclui cliente ou processo inteiro
        como(COLABORADORA, delete("/api/clientes/" + c)).andExpect(status().isForbidden());
        como(COLABORADORA, delete("/api/processos/" + p)).andExpect(status().isForbidden());
        // Cliente com processo nao pode ser excluido
        como(GESTORA, delete("/api/clientes/" + c)).andExpect(status().isConflict());
        // Processo sem vinculos pode; depois o cliente tambem
        como(GESTORA, delete("/api/processos/" + p)).andExpect(status().isNoContent());
        como(GESTORA, delete("/api/clientes/" + c)).andExpect(status().isNoContent());
        como(GESTORA, get("/api/clientes/" + c)).andExpect(status().isNotFound());
    }

    @Test
    void lancamentoPagoEPendente() throws Exception {
        long c = novoCliente("Cliente Financeiro");
        long l = id(como(GESTORA, post("/api/clientes/" + c + "/lancamentos",
                "{\"tipo\":\"ENTRADA\",\"categoria\":\"HONORARIOS\",\"descricao\":\"Parcela\",\"valor\":100,\"vencimento\":\"2031-01-10\"}")), "$.id");
        como(GESTORA, get("/api/clientes/" + c + "/financeiro")).andExpect(status().isOk())
                .andExpect(jsonPath("$..situacao").value(hasItem("PENDENTE")));
        como(GESTORA, post("/api/clientes/" + c + "/lancamentos",
                "{\"tipo\":\"ENTRADA\",\"categoria\":\"HONORARIOS\",\"descricao\":\"X\",\"valor\":0,\"vencimento\":\"2031-01-10\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.erro").value("O valor deve ser maior que zero"));
    }
}
