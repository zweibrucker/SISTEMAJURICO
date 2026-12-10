package br.com.projetoadv.historico;

import br.com.projetoadv.TesteApi;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class HistoricoApiTest extends TesteApi {

    private long criarCliente(String nome) throws Exception {
        String resp = como(GESTORA, post("/api/clientes", "{\"nome\":\"" + nome + "\",\"tipo\":\"PF\",\"telefone\":\"11999990000\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(resp, "$.id")).longValue();
    }

    @Test
    void registraCriacaoAlteracaoEQuemFez() throws Exception {
        long id = criarCliente("Cliente Historico");
        como(COLABORADORA, put("/api/clientes/" + id, "{\"nome\":\"Cliente Historico\",\"tipo\":\"PF\",\"telefone\":\"11988887777\"}"))
                .andExpect(status().isOk());

        como(COLABORADORA, get("/api/historico?clienteId=" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                // mais recente primeiro
                .andExpect(jsonPath("$[0].acao").value("ALTEROU"))
                .andExpect(jsonPath("$[0].usuarioNome").value("Colaboradora Teste"))
                .andExpect(jsonPath("$[0].detalhes").value("telefone: 11999990000 → 11988887777"))
                .andExpect(jsonPath("$[1].acao").value("CRIOU"))
                .andExpect(jsonPath("$[1].usuarioNome").value("Gestora Teste"))
                .andExpect(jsonPath("$[1].descricao").value("Cliente Cliente Historico"));
    }

    @Test
    void salvarSemMudarNadaNaoRegistra() throws Exception {
        long id = criarCliente("Cliente Sem Mudanca");
        como(GESTORA, put("/api/clientes/" + id, "{\"nome\":\"Cliente Sem Mudanca\",\"tipo\":\"PF\",\"telefone\":\"11999990000\"}"))
                .andExpect(status().isOk());
        como(GESTORA, get("/api/historico?clienteId=" + id)).andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void processoApareceNaFichaDoClienteEExclusaoFicaRegistrada() throws Exception {
        long cliente = criarCliente("Cliente Do Processo");
        String resp = como(GESTORA, post("/api/processos",
                "{\"numero\":\"0009999-11.2026.8.26.0100\",\"clienteId\":" + cliente + ",\"status\":\"ATIVO\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long processo = ((Number) JsonPath.read(resp, "$.id")).longValue();
        como(GESTORA, delete("/api/processos/" + processo)).andExpect(status().isNoContent());

        como(GESTORA, get("/api/historico?processoId=" + processo))
                .andExpect(jsonPath("$[*].acao").value(contains("EXCLUIU", "CRIOU")));
        como(GESTORA, get("/api/historico?clienteId=" + cliente))
                .andExpect(jsonPath("$[*].entidade").value(hasItem("PROCESSO")));
    }

    @Test
    void historicoGeralSoParaGestor() throws Exception {
        criarCliente("Cliente Geral");
        como(COLABORADORA, get("/api/historico")).andExpect(status().isForbidden());
        como(GESTORA, get("/api/historico?entidade=CLIENTE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].entidade").value(everyItem(is("CLIENTE"))));
    }
}
