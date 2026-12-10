package br.com.projetoadv.busca;

import br.com.projetoadv.TesteApi;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class BuscaApiTest extends TesteApi {

    private static boolean criado;

    @BeforeEach
    void dados() throws Exception {
        if (criado) return;
        criado = true;
        String resp = como(GESTORA, post("/api/clientes",
                "{\"nome\":\"Conceição Brandão\",\"tipo\":\"PF\",\"documento\":\"529.982.247-25\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long cliente = ((Number) JsonPath.read(resp, "$.id")).longValue();
        como(GESTORA, post("/api/processos",
                "{\"numero\":\"0004321-55.2026.8.26.0100\",\"clienteId\":" + cliente + ",\"status\":\"ATIVO\",\"parteContraria\":\"Banco Xpto\"}"))
                .andExpect(status().isOk());
        long eu = usuarios.findByEmail(GESTORA).orElseThrow().getId();
        como(GESTORA, post("/api/tarefas",
                "{\"titulo\":\"Contestação Brandão\",\"atribuidoAId\":" + eu + ",\"clienteId\":" + cliente + "}"))
                .andExpect(status().isOk());
    }

    @Test
    void nomeSemAcento() throws Exception {
        como(COLABORADORA, get("/api/busca?q=conceicao"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clientes[0].nome").value("Conceição Brandão"));
    }

    @Test
    void cpfComOuSemPontuacao() throws Exception {
        como(COLABORADORA, get("/api/busca?q=52998224725")).andExpect(jsonPath("$.clientes.length()").value(1));
        como(COLABORADORA, get("/api/busca?q=529.982")).andExpect(jsonPath("$.clientes.length()").value(1));
    }

    @Test
    void numeroDoProcessoParteContrariaEClienteDoProcesso() throws Exception {
        como(COLABORADORA, get("/api/busca?q=00043215520")).andExpect(jsonPath("$.processos[0].numero").value("0004321-55.2026.8.26.0100"));
        como(COLABORADORA, get("/api/busca?q=xpto")).andExpect(jsonPath("$.processos.length()").value(1));
        como(COLABORADORA, get("/api/busca?q=brandao"))
                .andExpect(jsonPath("$.processos[0].clienteNome").value("Conceição Brandão"))
                .andExpect(jsonPath("$.tarefas[0].titulo").value("Contestação Brandão"));
    }

    @Test
    void termoCurtoNaoBusca() throws Exception {
        como(COLABORADORA, get("/api/busca?q=c"))
                .andExpect(jsonPath("$.clientes").value(empty()))
                .andExpect(jsonPath("$.processos").value(empty()))
                .andExpect(jsonPath("$.tarefas").value(empty()));
    }
}
