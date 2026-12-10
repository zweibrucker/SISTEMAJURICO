package br.com.projetoadv.prazo;

import br.com.projetoadv.TesteApi;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class FeriadoApiTest extends TesteApi {

    @Test
    void anoTrazNacionaisERecesso() throws Exception {
        como(COLABORADORA, get("/api/feriados?ano=2026"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ano").value(2026))
                .andExpect(jsonPath("$.automaticos[0].tipo").value("RECESSO"))
                .andExpect(jsonPath("$.automaticos[?(@.descricao == 'Tiradentes')].data").value(hasItem("2026-04-21")));
    }

    @Test
    void somarPrazoPeloServidor() throws Exception {
        como(COLABORADORA, get("/api/prazos/somar?data=2026-12-15&dias=4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value("2027-01-21"));
    }

    @Test
    void soAGestoraCadastraFeriado() throws Exception {
        String json = "{\"data\":\"2031-07-09\",\"descricao\":\"Data magna\"}";
        como(COLABORADORA, post("/api/feriados", json)).andExpect(status().isForbidden());

        como(GESTORA, post("/api/feriados", json)).andExpect(status().isOk());
        como(COLABORADORA, get("/api/prazos/somar?data=2031-07-08&dias=1")) // 09/07/2031 (quarta) vira nao util
                .andExpect(jsonPath("$.data").value("2031-07-10"));
        como(COLABORADORA, get("/api/feriados/dias?de=2031-07-01&ate=2031-07-31"))
                .andExpect(jsonPath("$[*].descricao").value(hasItem("Data magna")));
    }

    @Test
    void validaPeriodoEDescricao() throws Exception {
        como(GESTORA, post("/api/feriados", "{\"data\":\"2031-08-10\",\"ate\":\"2031-08-01\",\"descricao\":\"X\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erro").value(containsString("fim do período")));
        como(GESTORA, post("/api/feriados", "{\"data\":\"2031-08-10\",\"descricao\":\" \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erro").value("Informe a descrição"));
    }

    @Test
    void carnavalLigaEDesliga() throws Exception {
        como(COLABORADORA, put("/api/feriados/carnaval", "{\"contar\":false}")).andExpect(status().isForbidden());
        como(GESTORA, put("/api/feriados/carnaval", "{\"contar\":false}"))
                .andExpect(jsonPath("$.carnaval").value(false));
        como(COLABORADORA, get("/api/prazos/somar?data=2027-02-03&dias=3")).andExpect(jsonPath("$.data").value("2027-02-08"));
        como(GESTORA, put("/api/feriados/carnaval", "{\"contar\":true}")).andExpect(jsonPath("$.carnaval").value(true));
        como(COLABORADORA, get("/api/prazos/somar?data=2027-02-03&dias=3")).andExpect(jsonPath("$.data").value("2027-02-10"));
    }
}
