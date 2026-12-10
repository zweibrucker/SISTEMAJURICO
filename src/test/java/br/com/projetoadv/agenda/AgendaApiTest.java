package br.com.projetoadv.agenda;

import br.com.projetoadv.TesteApi;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Agenda: cadastro, validacoes e regra de choque de horario (datas em 2031 para nao misturar com outros testes). */
class AgendaApiTest extends TesteApi {

    private static final String DIA = "2031-05-06";

    private String atividade(String titulo, String tipo, String inicio, String fim, long responsavel) {
        return "{\"titulo\":\"%s\",\"tipo\":\"%s\",\"inicio\":\"%sT%s\",%s\"responsavelId\":%d}"
                .formatted(titulo, tipo, DIA, inicio, fim == null ? "" : "\"fim\":\"" + DIA + "T" + fim + "\",", responsavel);
    }

    @Test
    void validacoes() throws Exception {
        long eu = idUsuario(GESTORA);
        como(GESTORA, post("/api/agenda", atividade("X", "OUTRO", "10:00", "09:00", eu))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erro").value("O horário de término deve ser depois do início."));
        como(GESTORA, post("/api/agenda", atividade("X", "OUTRO", "18:00", "18:00", eu))).andExpect(status().isBadRequest());
        como(GESTORA, post("/api/agenda", atividade("", "OUTRO", "10:00", null, eu))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erro").value("Informe o título"));
        como(GESTORA, post("/api/agenda", "{\"titulo\":\"X\",\"tipo\":\"OUTRO\",\"inicio\":\"" + DIA + "T10:00\",\"processoId\":999999}"))
                .andExpect(status().is4xxClientError()).andExpect(jsonPath("$.erro").value("Processo não encontrado."));
        como(GESTORA, get("/api/agenda?de=2031-01-01&ate=2031-06-01")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erro").value(containsString("62 dias")));
    }

    @Test
    void choqueDeHorarioDaMesmaPessoa() throws Exception {
        long ana = idUsuario(GESTORA), fabi = idUsuario(COLABORADORA);
        long reuniao = id(como(GESTORA, post("/api/agenda", atividade("Reunião", "REUNIAO", "15:00", null, ana))).andExpect(status().isOk()), "$.id");

        // Sem termino a reuniao ocupa 15:00-16:00
        como(GESTORA, post("/api/agenda", atividade("Outra", "REUNIAO", "15:00", null, ana))).andExpect(status().isConflict());
        como(GESTORA, post("/api/agenda", atividade("Ligação", "TAREFA", "15:30", null, ana))).andExpect(status().isConflict());
        como(GESTORA, post("/api/agenda", atividade("Ligação", "TAREFA", "14:30", "15:10", ana))).andExpect(status().isConflict());
        // Encostar nao e choque; outra pessoa pode; prazo nao ocupa horario
        como(GESTORA, post("/api/agenda", atividade("Revisão", "TAREFA", "16:00", null, ana))).andExpect(status().isOk());
        como(GESTORA, post("/api/agenda", atividade("Estudo", "TAREFA", "14:00", "15:00", ana))).andExpect(status().isOk());
        como(GESTORA, post("/api/agenda", atividade("Reunião Fabi", "REUNIAO", "15:00", null, fabi))).andExpect(status().isOk());
        como(GESTORA, post("/api/agenda", atividade("Prazo X", "PRAZO", "15:00", null, ana))).andExpect(status().isOk());
        // Editar a propria atividade no mesmo horario nao conflita com ela mesma
        como(GESTORA, put("/api/agenda/" + reuniao, atividade("Reunião de hoje", "REUNIAO", "15:00", null, ana))).andExpect(status().isOk());
    }

    @Test
    void concluirFiltrarEExcluir() throws Exception {
        long fabi = idUsuario(COLABORADORA);
        long id = id(como(GESTORA, post("/api/agenda", atividade("Diligência", "DILIGENCIA", "08:00", null, fabi))), "$.id");
        como(GESTORA, patch("/api/agenda/" + id + "/concluido", "{\"concluido\":true}")).andExpect(jsonPath("$.concluido").value(true));
        como(COLABORADORA, get("/api/agenda?de=" + DIA + "&ate=" + DIA + "&responsavel=" + fabi))
                .andExpect(jsonPath("$[*].titulo").value(hasItem("Diligência")))
                .andExpect(jsonPath("$[*].responsavelId").value(everyItem(is((int) fabi))));
        como(GESTORA, delete("/api/agenda/" + id)).andExpect(status().isNoContent());
        como(GESTORA, get("/api/agenda/" + id)).andExpect(status().isNotFound());
    }
}
