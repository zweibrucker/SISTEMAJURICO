package br.com.projetoadv.tribunal;

import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Cliente da API publica do Diario de Justica Eletronico Nacional (comunicaapi.pje.jus.br).
 * Nao precisa de chave. Busca as comunicacoes em nome de uma OAB num periodo.
 */
@Component
public class Djen {

    static final String URL = "https://comunicaapi.pje.jus.br/api/v1/comunicacao";
    private static final int POR_PAGINA = 100;
    private static final int MAX_PAGINAS = 10;

    public record Comunicacao(long id, LocalDate data, String tribunal, String tipo, String orgao,
                              String numeroProcesso, String texto, String link) {}

    public List<Comunicacao> buscar(String numeroOab, String uf, LocalDate de, LocalDate ate) {
        var lista = new ArrayList<Comunicacao>();
        for (int pagina = 1; pagina <= MAX_PAGINAS; pagina++) {
            String url = URL + "?numeroOab=" + enc(numeroOab) + "&ufOab=" + enc(uf)
                    + "&dataDisponibilizacaoInicio=" + de + "&dataDisponibilizacaoFim=" + ate
                    + "&itensPorPagina=" + POR_PAGINA + "&pagina=" + pagina;
            JsonNode r = Json.enviar(Json.para(url).GET());
            JsonNode itens = r.path("items");
            itens.forEach(i -> lista.add(ler(i)));
            if (itens.size() < POR_PAGINA) break;
        }
        return lista;
    }

    static Comunicacao ler(JsonNode i) {
        String numero = Json.txt(i, "numeroprocessocommascara");
        if (numero == null) numero = Json.txt(i, "numero_processo");
        return new Comunicacao(i.path("id").asLong(), LocalDate.parse(Json.txt(i, "data_disponibilizacao")),
                Json.txt(i, "siglaTribunal"), Json.txt(i, "tipoComunicacao"), Json.txt(i, "nomeOrgao"),
                numero, textoSimples(Json.txt(i, "texto")), Json.txt(i, "link"));
    }

    /** O diario manda o texto em HTML: guardamos so o texto, com as quebras de linha. */
    static String textoSimples(String html) {
        if (html == null) return null;
        String t = html.replaceAll("(?i)<br\\s*/?>|</p>|</div>|</tr>|</li>|</h\\d>", "\n")
                .replaceAll("(?i)</td>", " ")
                .replaceAll("<[^>]*>", "");
        t = org.springframework.web.util.HtmlUtils.htmlUnescape(t)
                .replace(' ', ' ')
                .replaceAll("[ \\t]+", " ")
                .replaceAll(" *\\n *", "\n")
                .replaceAll("\\n{3,}", "\n\n")
                .trim();
        return t.length() > 20000 ? t.substring(0, 19990) + "…" : t;
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }
}
