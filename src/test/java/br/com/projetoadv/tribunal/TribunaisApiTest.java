package br.com.projetoadv.tribunal;

import br.com.projetoadv.TesteApi;
import br.com.projetoadv.repository.ConfiguracaoRepository;
import br.com.projetoadv.repository.MovimentacaoRepository;
import br.com.projetoadv.repository.PublicacaoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Intimacoes (DJEN) e movimentacoes (DataJud) com os dois servicos simulados: nada sai para a internet. */
class TribunaisApiTest extends TesteApi {

    @MockitoBean Djen djen;
    @MockitoBean Datajud datajud;

    @Autowired PublicacaoRepository publicacoes;
    @Autowired MovimentacaoRepository movimentacoes;
    @Autowired ConfiguracaoRepository configuracoes;

    @BeforeEach
    void oabDaGestora() {
        var g = usuarios.findByEmail(GESTORA).orElseThrow();
        if (g.getOabNumero() == null) {
            g.setOabNumero("123.456");
            g.setUf("SP");
            usuarios.save(g);
        }
    }

    private long novoProcesso(String numero) throws Exception {
        long c = novoCliente("Cliente Tribunais " + numero);
        return id(como(GESTORA, post("/api/processos", "{\"numero\":\"" + numero + "\",\"clienteId\":" + c
                + ",\"responsavelId\":" + idUsuario(GESTORA) + "}")), "$.id");
    }

    @Test
    void intimacaoDoDjenEntraUmaVezVinculaAoProcessoEViraAlerta() throws Exception {
        long proc = novoProcesso("0007001-11.2026.8.26.0100");
        when(djen.buscar(eq("123456"), eq("SP"), any(), any())).thenReturn(List.of(
                new Djen.Comunicacao(9001L, LocalDate.now(), "TJSP", "Intimação", "1ª Vara Cível",
                        "0007001-11.2026.8.26.0100", "Fica a parte intimada.", "https://exemplo.jus.br/doc")));

        como(COLABORADORA, post("/api/tribunais/atualizar", "")).andExpect(status().isOk())
                .andExpect(jsonPath("$.novasIntimacoes").value(1))
                .andExpect(jsonPath("$.status.djenUltima").isNotEmpty());
        // Mesma comunicacao de novo: nao duplica
        como(COLABORADORA, post("/api/tribunais/atualizar", "")).andExpect(jsonPath("$.novasIntimacoes").value(0));

        var pub = publicacoes.findAll().stream().filter(p -> p.getDjenId() == 9001L).findFirst().orElseThrow();
        como(GESTORA, get("/api/tribunais/intimacoes"))
                .andExpect(jsonPath("$[?(@.id == " + pub.getId() + ")].processoId").value((int) proc))
                .andExpect(jsonPath("$[?(@.id == " + pub.getId() + ")].advogadoNome").value("Gestora Teste"));

        String alerta = "$[?(@.alerta.chave == 'I" + pub.getId() + "')]";
        como(GESTORA, get("/api/alertas")).andExpect(jsonPath(alerta + ".meu").value(true))
                .andExpect(jsonPath(alerta + ".alerta.gravidade").value("HOJE"));

        como(GESTORA, patch("/api/tribunais/intimacoes/" + pub.getId(), "{\"lida\":true}")).andExpect(status().isOk());
        como(GESTORA, get("/api/alertas")).andExpect(jsonPath(alerta).value(empty()));
    }

    @Test
    void primeiraConsultaDoDatajudEntraComoLidaEDepoisSoAsNovasAlertam() throws Exception {
        long proc = novoProcesso("0007002-22.2026.5.02.0001");
        var m1 = new Datajud.Movimento(LocalDateTime.of(2026, 3, 1, 10, 0), 26, "Distribuído por sorteio", null);
        var m2 = new Datajud.Movimento(LocalDateTime.of(2026, 3, 5, 14, 30), 51, "Conclusão", "tipo de conclusão: Despacho");
        var m3 = new Datajud.Movimento(LocalDateTime.of(2026, 4, 2, 9, 15), 11010, "Mero expediente", null);

        when(datajud.movimentos(eq("00070022220265020001"), anyString())).thenReturn(List.of(m1, m2));
        como(GESTORA, post("/api/tribunais/processos/" + proc + "/atualizar", "")).andExpect(jsonPath("$.novas").value(0));
        como(GESTORA, get("/api/tribunais/processos/" + proc))
                .andExpect(jsonPath("$.movimentacoes.length()").value(2))
                .andExpect(jsonPath("$.movimentacoes[0].nome").value("Conclusão"))
                .andExpect(jsonPath("$.movimentacoes[*].lida").value(everyItem(is(true))))
                .andExpect(jsonPath("$.consultavel").value(true));

        when(datajud.movimentos(eq("00070022220265020001"), anyString())).thenReturn(List.of(m1, m2, m3));
        como(GESTORA, post("/api/tribunais/processos/" + proc + "/atualizar", "")).andExpect(jsonPath("$.novas").value(1));

        String alerta = "$[?(@.alerta.chave == 'M" + proc + "')]";
        como(GESTORA, get("/api/alertas")).andExpect(jsonPath(alerta + ".alerta.titulo").value("Mero expediente"));
        como(GESTORA, post("/api/tribunais/processos/" + proc + "/lidas", "")).andExpect(status().isNoContent());
        como(GESTORA, get("/api/alertas")).andExpect(jsonPath(alerta).value(empty()));
    }

    @Test
    void chaveRecusadaApareceNoStatusESoGestoraTroca() throws Exception {
        novoProcesso("0007003-33.2026.8.26.0100");
        when(datajud.movimentos(anyString(), anyString())).thenThrow(new Datajud.ChaveRecusada());

        como(COLABORADORA, post("/api/tribunais/atualizar", "")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status.datajudErro").value(containsString("recusou a chave")));

        como(COLABORADORA, put("/api/tribunais/chave", "{\"chave\":\"outra\"}")).andExpect(status().isForbidden());
        como(GESTORA, put("/api/tribunais/chave", "{\"chave\":\"APIKey chave-nova\"}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.datajudErro").doesNotExist())
                .andExpect(jsonPath("$.chaveConfigurada").value(true));
        assertThat(configuracoes.findById(Tribunais.CHAVE_DATAJUD).orElseThrow().getValor()).isEqualTo("chave-nova");
        configuracoes.deleteById(Tribunais.CHAVE_DATAJUD); // volta a chave dos testes
    }

    @Test
    void chaveRecusadaBuscaANovaNaWikiETentaDeNovo() throws Exception {
        long proc = novoProcesso("0007005-55.2026.8.26.0100");
        when(datajud.movimentos(anyString(), eq("chave-de-teste"))).thenThrow(new Datajud.ChaveRecusada());
        when(datajud.movimentos(eq("00070055520268260100"), eq("chave-da-wiki"))).thenReturn(List.of(
                new Datajud.Movimento(LocalDateTime.of(2026, 6, 1, 8, 0), 26, "Distribuído", null)));
        when(datajud.chavePublicada()).thenReturn("chave-da-wiki");

        como(GESTORA, post("/api/tribunais/processos/" + proc + "/atualizar", "")).andExpect(status().isOk());
        assertThat(movimentacoes.existsByProcessoId(proc)).isTrue();
        assertThat(configuracoes.findById(Tribunais.CHAVE_DATAJUD).orElseThrow().getValor()).isEqualTo("chave-da-wiki");
        configuracoes.deleteById(Tribunais.CHAVE_DATAJUD); // volta a chave dos testes
    }

    @Test
    void numeroForaDoPadraoCnjNaoConsulta() throws Exception {
        long proc = novoProcesso("123/2020");
        como(GESTORA, get("/api/tribunais/processos/" + proc)).andExpect(jsonPath("$.consultavel").value(false));
        como(GESTORA, post("/api/tribunais/processos/" + proc + "/atualizar", "")).andExpect(status().isBadRequest());
    }

    @Test
    void criarPrazoContaDiasUteisEVinculaATarefa() throws Exception {
        long proc = novoProcesso("0007006-66.2033.5.05.0001");
        // Sexta-feira 07/10/2033; 12/10 (N. Sra. Aparecida) cai no meio da contagem
        when(djen.buscar(any(), any(), any(), any())).thenReturn(List.of(
                new Djen.Comunicacao(9006L, LocalDate.of(2033, 10, 7), "TRT5", "Intimação", "1ª Vara do Trabalho de Salvador",
                        "0007006-66.2033.5.05.0001", "Prazo para manifestação.", null)));
        como(GESTORA, post("/api/tribunais/atualizar", "")).andExpect(status().isOk());
        long pub = publicacoes.findAll().stream().filter(p -> p.getDjenId() == 9006L).findFirst().orElseThrow().getId();

        como(GESTORA, get("/api/tribunais/intimacoes/" + pub + "/contagem?dias=15")).andExpect(status().isOk())
                .andExpect(jsonPath("$.publicada").value("2033-10-10"))
                .andExpect(jsonPath("$.inicio").value("2033-10-11"))
                .andExpect(jsonPath("$.vencimento").value("2033-11-01"))
                .andExpect(jsonPath("$.prazoFinal").value("2033-10-28"))
                .andExpect(jsonPath("$.naoUteis[0].descricao").value("Nossa Senhora Aparecida"));
        como(GESTORA, get("/api/tribunais/intimacoes/" + pub + "/contagem?dias=0")).andExpect(status().isBadRequest());

        long tarefa = id(como(GESTORA, post("/api/tarefas", "{\"titulo\":\"Prazo: manifestação\",\"atribuidoAId\":"
                + idUsuario(GESTORA) + ",\"prazo\":\"2033-10-28\",\"prazoFatal\":\"2033-11-01\",\"processoId\":" + proc + "}")),
                "$.tarefa.id");
        como(GESTORA, put("/api/tribunais/intimacoes/" + pub + "/tarefa", "{\"tarefaId\":" + tarefa + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lida").value(true))
                .andExpect(jsonPath("$.tarefaId").value((int) tarefa))
                .andExpect(jsonPath("$.tarefaPrazoFatal").value("2033-11-01"));

        // Excluir a tarefa mantem a intimacao, sem o vinculo
        como(GESTORA, delete("/api/tarefas/" + tarefa)).andExpect(status().isNoContent());
        assertThat(publicacoes.findById(pub).orElseThrow().getTarefa()).isNull();
    }

    @Test
    void excluirProcessoLevaAsMovimentacoesEMantemAIntimacao() throws Exception {
        long proc = novoProcesso("0007004-44.2026.8.26.0100");
        when(datajud.movimentos(eq("00070044420268260100"), anyString())).thenReturn(List.of(
                new Datajud.Movimento(LocalDateTime.of(2026, 5, 1, 8, 0), 26, "Distribuído", null)));
        when(djen.buscar(any(), any(), any(), any())).thenReturn(List.of(
                new Djen.Comunicacao(9004L, LocalDate.now(), "TJSP", "Intimação", "2ª Vara",
                        "0007004-44.2026.8.26.0100", "Texto", null)));
        como(GESTORA, post("/api/tribunais/atualizar", "")).andExpect(status().isOk());
        assertThat(movimentacoes.existsByProcessoId(proc)).isTrue();

        como(GESTORA, delete("/api/processos/" + proc)).andExpect(status().isNoContent());
        assertThat(movimentacoes.existsByProcessoId(proc)).isFalse();
        var pub = publicacoes.findAll().stream().filter(p -> p.getDjenId() == 9004L).findFirst().orElseThrow();
        assertThat(pub.getProcesso()).isNull();
    }
}
