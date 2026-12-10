package br.com.projetoadv.tribunal;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/** Regras de leitura dos dados dos tribunais (sem internet). */
class TribunaisLeituraTest {

    @Test
    void tribunalPeloNumeroCnj() {
        assertThat(Datajud.tribunal("00012345620268260100")).isEqualTo("tjsp");
        assertThat(Datajud.tribunal("00012345620268070001")).isEqualTo("tjdft");
        assertThat(Datajud.tribunal("00012345620265020001")).isEqualTo("trt2");
        assertThat(Datajud.tribunal("00012345620265000001")).isEqualTo("tst");
        assertThat(Datajud.tribunal("00012345620264030001")).isEqualTo("trf3");
        assertThat(Datajud.tribunal("00012345620266260001")).isEqualTo("tre-sp");
        assertThat(Datajud.tribunal("00012345620263000001")).isEqualTo("stj");
        assertThat(Datajud.tribunal("00012345620269260001")).isEqualTo("tjmsp");
        assertThat(Datajud.tribunal("00012345620268990100")).isNull();
        assertThat(Datajud.tribunal("1232020")).isNull();
        assertThat(Datajud.tribunal(null)).isNull();
    }

    @Test
    void datasDoDatajud() {
        // Com fuso (UTC) vira horario de Brasilia
        assertThat(Datajud.data("2024-03-05T17:20:00.000Z")).isEqualTo(LocalDateTime.of(2024, 3, 5, 14, 20));
        assertThat(Datajud.data("2024-03-05T14:20:00")).isEqualTo(LocalDateTime.of(2024, 3, 5, 14, 20));
        assertThat(Datajud.data("20190712101601")).isEqualTo(LocalDateTime.of(2019, 7, 12, 10, 16, 1));
        assertThat(Datajud.data("lixo")).isNull();
    }

    @Test
    void chaveNaPaginaDaWiki() {
        String html = "<p>utilize o formato \"Authorization: APIKey [Chave Pública]\"</p>"
                + "<p><strong>APIKey atual</strong>: <code>Authorization: APIKey cDZHYzlZa0JadVREZDJC==</code></p>";
        assertThat(Datajud.chaveNaPagina(html)).isEqualTo("cDZHYzlZa0JadVREZDJC==");
        assertThat(Datajud.chaveNaPagina("<p>nada aqui</p>")).isNull();
    }

    @Test
    void textoDoDiarioSemHtml() {
        String html = "<p>Fica <b>intimada</b> a parte&nbsp;autora.</p><br>Prazo: 15 dias &amp; custas.<table><tr><td>A</td><td>B</td></tr></table>";
        assertThat(Djen.textoSimples(html)).isEqualTo("Fica intimada a parte autora.\n\nPrazo: 15 dias & custas.A B");
        assertThat(Djen.textoSimples(null)).isNull();
    }

    @Test
    void itemDoDjen() {
        JsonNode i = Json.MAPPER.readTree("""
                {"id": 807075306, "data_disponibilizacao": "2026-12-08", "siglaTribunal": "TJSP",
                 "tipoComunicacao": "Citação", "nomeOrgao": "1ª Vara", "numero_processo": "00032134620198260358",
                 "numeroprocessocommascara": "0003213-46.2019.8.26.0358", "texto": "<p>Cite-se.</p>",
                 "link": "https://exemplo.jus.br/doc"}""");
        var c = Djen.ler(i);
        assertThat(c.id()).isEqualTo(807075306L);
        assertThat(c.data()).isEqualTo(LocalDate.of(2026, 12, 8));
        assertThat(c.numeroProcesso()).isEqualTo("0003213-46.2019.8.26.0358");
        assertThat(c.tipo()).isEqualTo("Citação");
        assertThat(c.texto()).isEqualTo("Cite-se.");
    }
}
