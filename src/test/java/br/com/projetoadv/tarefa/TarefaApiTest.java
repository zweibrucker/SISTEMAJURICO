package br.com.projetoadv.tarefa;

import br.com.projetoadv.TesteApi;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class TarefaApiTest extends TesteApi {

    private String tarefa(String titulo, long responsavel, String extra) {
        return "{\"titulo\":\"" + titulo + "\",\"atribuidoAId\":" + responsavel + (extra.isEmpty() ? "" : "," + extra) + "}";
    }

    @Test
    void modelosEValidacoesDePrazo() throws Exception {
        long ana = idUsuario(GESTORA);
        como(COLABORADORA, get("/api/tarefas/modelos")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(greaterThan(5)));
        como(GESTORA, post("/api/tarefas", tarefa("X", ana, "\"prazo\":\"2031-01-10\",\"prazoFatal\":\"2031-01-09\""))).andExpect(status().isBadRequest());
        como(GESTORA, post("/api/tarefas", tarefa("X", ana, "\"dataInicio\":\"2031-01-10\",\"prazoFatal\":\"2031-01-09\""))).andExpect(status().isBadRequest());
        como(GESTORA, post("/api/tarefas", tarefa("", ana, ""))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erro").value("Informe o que precisa ser feito"));
    }

    @Test
    void processoPrecisaSerDoCliente() throws Exception {
        long joao = novoCliente("João Tarefa"), maria = novoCliente("Maria Tarefa");
        long proc = id(como(GESTORA, post("/api/processos", "{\"numero\":\"0007777-11.2026.8.26.0100\",\"clienteId\":" + joao + "}")), "$.id");
        como(GESTORA, post("/api/tarefas", tarefa("X", idUsuario(GESTORA), "\"clienteId\":" + maria + ",\"processoId\":" + proc)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void statusSubtarefasEComentarios() throws Exception {
        long ana = idUsuario(GESTORA), fabi = idUsuario(COLABORADORA);
        long t = id(como(GESTORA, post("/api/tarefas", tarefa("Contestação", fabi, "\"subtarefas\":[\"Ler a inicial\",\"Redigir\"]"))), "$.tarefa.id");

        como(COLABORADORA, patch("/api/tarefas/" + t + "/status", "{\"status\":\"EM_ANDAMENTO\"}")).andExpect(jsonPath("$.status").value("EM_ANDAMENTO"));
        long sub = id(como(COLABORADORA, get("/api/tarefas/" + t)), "$.subtarefas[0].id");
        como(COLABORADORA, patch("/api/tarefas/" + t + "/subtarefas/" + sub, "{\"concluida\":true}")).andExpect(status().isOk());
        como(COLABORADORA, get("/api/tarefas/" + t)).andExpect(jsonPath("$.tarefa.subtarefasFeitas").value(1));

        como(COLABORADORA, post("/api/tarefas/" + t + "/comentarios", "{\"texto\":\"   \"}")).andExpect(status().isBadRequest());
        long msgAna = id(como(GESTORA, post("/api/tarefas/" + t + "/comentarios", "{\"texto\":\"Prioridade!\"}")), "$.id");
        // Ninguem apaga a mensagem de outra pessoa, exceto o gestor
        como(COLABORADORA, delete("/api/tarefas/" + t + "/comentarios/" + msgAna)).andExpect(status().isForbidden());
        long msgFabi = id(como(COLABORADORA, post("/api/tarefas/" + t + "/comentarios", "{\"texto\":\"Ok\"}")), "$.id");
        como(GESTORA, delete("/api/tarefas/" + t + "/comentarios/" + msgFabi)).andExpect(status().isNoContent());
    }

    @Test
    void quemPodeExcluir() throws Exception {
        long ana = idUsuario(GESTORA), fabi = idUsuario(COLABORADORA);
        long daAna = id(como(GESTORA, post("/api/tarefas", tarefa("Só da Ana", ana, ""))), "$.tarefa.id");
        long daFabi = id(como(COLABORADORA, post("/api/tarefas", tarefa("Só da Fabi", fabi, ""))), "$.tarefa.id");

        como(COLABORADORA, get("/api/tarefas/" + daAna)).andExpect(jsonPath("$.podeExcluir").value(false));
        como(COLABORADORA, delete("/api/tarefas/" + daAna)).andExpect(status().isForbidden());
        como(COLABORADORA, delete("/api/tarefas/" + daFabi)).andExpect(status().isNoContent());
        como(GESTORA, delete("/api/tarefas/" + daAna)).andExpect(status().isNoContent());
        como(GESTORA, get("/api/tarefas/" + daAna)).andExpect(status().isNotFound());
    }
}
