package br.com.projetoadv.processo;

import br.com.projetoadv.TesteApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Processos e servicos: analise juridica, revisao, processo administrativo e consultoria ao lado do processo judicial. */
class ServicoApiTest extends TesteApi {

    private long cliente;

    @BeforeEach
    void cliente() throws Exception {
        cliente = id(como(GESTORA, post("/api/clientes", "{\"nome\":\"Cliente Serviços\",\"tipo\":\"PF\"}")), "$.id");
    }

    private String servico(String tipo, String titulo, String extra) {
        return "{\"tipo\":\"" + tipo + "\",\"titulo\":" + (titulo == null ? "null" : "\"" + titulo + "\"")
                + ",\"clienteId\":" + cliente + extra + "}";
    }

    @Test
    void analiseSemNumeroAparecePeloTitulo() throws Exception {
        como(GESTORA, post("/api/processos", servico("ANALISE", "Análise do contrato social", "")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tipo").value("ANALISE"))
                .andExpect(jsonPath("$.tipoRotulo").value("Análise jurídica"))
                .andExpect(jsonPath("$.numero").value(nullValue()))
                .andExpect(jsonPath("$.referencia").value("Análise do contrato social"))
                .andExpect(jsonPath("$.status").value("ATIVO"));
        // Varios servicos sem numero convivem (o unique do numero ignora vazios)
        como(GESTORA, post("/api/processos", servico("REVISAO", "Revisão do contrato de locação", ""))).andExpect(status().isOk());
        como(GESTORA, post("/api/processos", servico("CONSULTORIA", "Notificação extrajudicial", ""))).andExpect(status().isOk());
        como(COLABORADORA, get("/api/processos?cliente=" + cliente))
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[*].tipo", containsInAnyOrder("ANALISE", "REVISAO", "CONSULTORIA")));
    }

    @Test
    void validacoesPorTipo() throws Exception {
        como(GESTORA, post("/api/processos", servico("ANALISE", null, ""))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erro").value("Informe o título do serviço."));
        como(GESTORA, post("/api/processos", servico("JUDICIAL", "Sem número", ""))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erro").value("Informe o número do processo."));
        // Status de servico nao vale no judicial e vice-versa
        como(GESTORA, post("/api/processos", servico("REVISAO", "Revisão", ",\"status\":\"SUSPENSO\""))).andExpect(status().isBadRequest());
        como(GESTORA, post("/api/processos", "{\"numero\":\"0007777-11.2026.8.26.0100\",\"clienteId\":" + cliente
                + ",\"status\":\"CONCLUIDO\"}")).andExpect(status().isBadRequest());
        como(GESTORA, post("/api/processos", servico("REVISAO", "Revisão", ",\"status\":\"AGUARDANDO_CLIENTE\"")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("AGUARDANDO_CLIENTE"));
    }

    @Test
    void administrativoGuardaProtocoloEOrgaoESoCamposDoTipo() throws Exception {
        como(GESTORA, post("/api/processos", servico("ADMINISTRATIVO", "Aposentadoria por idade",
                ",\"numero\":\" 123 456 \",\"vara\":\"INSS\",\"posicao\":\"Autor\",\"valorCausa\":1000")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.numero").value("123 456"))
                .andExpect(jsonPath("$.vara").value("INSS"))
                .andExpect(jsonPath("$.posicao").value(nullValue()))
                .andExpect(jsonPath("$.valorCausa").value(nullValue()))
                .andExpect(jsonPath("$.referencia").value("Aposentadoria por idade"));
    }

    @Test
    void prazoDeEntregaViraAlertaEBuscaAchaPeloTitulo() throws Exception {
        long id = id(como(GESTORA, post("/api/processos", servico("REVISAO", "Revisão do estatuto Quixaba",
                ",\"proximoPrazo\":\"" + LocalDate.now().plusDays(1) + "\",\"status\":\"AGUARDANDO_CLIENTE\""))), "$.id");
        como(GESTORA, get("/api/alertas"))
                .andExpect(jsonPath("$[?(@.alerta.chave == 'P" + id + "')].alerta.titulo").value(hasItem("Prazo de entrega")))
                .andExpect(jsonPath("$[?(@.alerta.chave == 'P" + id + "')].alerta.detalhe").value(hasItem("Revisão: Revisão do estatuto Quixaba")));
        como(COLABORADORA, get("/api/busca?q=quixaba"))
                .andExpect(jsonPath("$.processos[0].numero").value("Revisão do estatuto Quixaba"))
                .andExpect(jsonPath("$.processos[0].tipo").value("REVISAO"));
    }

    @Test
    void servicoNaoConsultaTribunais() throws Exception {
        long id = id(como(GESTORA, post("/api/processos", servico("ANALISE", "Parecer", ""))), "$.id");
        como(GESTORA, get("/api/tribunais/processos/" + id)).andExpect(jsonPath("$.consultavel").value(false));
        como(GESTORA, post("/api/tribunais/processos/" + id + "/atualizar", "")).andExpect(status().isBadRequest());
    }

    @Test
    void mudarDeTipoAjustaNumero() throws Exception {
        long id = id(como(GESTORA, post("/api/processos", "{\"numero\":\"0008888-22.2026.8.26.0100\",\"clienteId\":" + cliente + "}")), "$.id");
        como(GESTORA, put("/api/processos/" + id, servico("CONSULTORIA", "Acordo extrajudicial", ",\"numero\":\"0008888-22.2026.8.26.0100\"")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tipo").value("CONSULTORIA"))
                .andExpect(jsonPath("$.numero").value(nullValue()))
                .andExpect(jsonPath("$.referencia").value("Acordo extrajudicial"));
    }
}
