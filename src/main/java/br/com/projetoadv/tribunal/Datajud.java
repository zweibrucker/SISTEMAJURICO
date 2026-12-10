package br.com.projetoadv.tribunal;

import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.net.http.HttpRequest;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Cliente da API publica do DataJud (CNJ): movimentacoes de um processo pelo numero CNJ.
 * Precisa da chave publica divulgada pelo CNJ (datajud-wiki.cnj.jus.br/api-publica/acesso),
 * que o CNJ troca de tempos em tempos; por isso ela fica nas configuracoes do sistema.
 */
@Component
public class Datajud {

    static final String URL = "https://api-publica.datajud.cnj.jus.br/api_publica_%s/_search";

    public record Movimento(LocalDateTime dataHora, Integer codigo, String nome, String complemento) {}

    /** A chave foi recusada (trocada pelo CNJ ou digitada errada). */
    public static class ChaveRecusada extends RuntimeException {
        ChaveRecusada() { super("O DataJud recusou a chave de acesso. Atualize a chave pública do CNJ."); }
    }

    /** Siglas dos estados na ordem do codigo TR da numeracao CNJ (01 = AC ... 27 = TO). */
    private static final String[] UF = { "ac", "al", "ap", "am", "ba", "ce", "dft", "es", "go", "ma", "mt", "ms", "mg",
            "pa", "pb", "pr", "pe", "pi", "rj", "rn", "rs", "ro", "rr", "sc", "se", "sp", "to" };
    private static final Map<String, String> MILITAR = Map.of("13", "tjmmg", "21", "tjmrs", "26", "tjmsp");

    /**
     * Nome do indice do tribunal no DataJud a partir do numero CNJ (20 digitos: NNNNNNN DD AAAA J TR OOOO).
     * Ex.: justica 8 + TR 26 = tjsp; 5 + 02 = trt2; 4 + 03 = trf3. Null se o numero nao permitir saber.
     */
    public static String tribunal(String digitos) {
        if (digitos == null || digitos.length() != 20) return null;
        char j = digitos.charAt(13);
        String tr = digitos.substring(14, 16);
        int n = Integer.parseInt(tr);
        return switch (j) {
            case '8' -> n >= 1 && n <= 27 ? "tj" + UF[n - 1] : null;
            case '5' -> n == 0 ? "tst" : n <= 24 ? "trt" + n : null;
            case '4' -> n >= 1 && n <= 6 ? "trf" + n : null;
            case '6' -> n == 0 ? "tse" : n <= 27 ? "tre-" + (n == 7 ? "dft" : UF[n - 1]) : null;
            case '3' -> "stj";
            case '7' -> "stm";
            case '9' -> MILITAR.get(tr);
            default -> null;
        };
    }

    static final String WIKI = "https://datajud-wiki.cnj.jus.br/api-publica/acesso/";
    private static final java.util.regex.Pattern CHAVE_NA_WIKI =
            java.util.regex.Pattern.compile("APIKey\\s+([A-Za-z0-9+/=_-]{20,})");

    /** Chave publica que o CNJ divulga na wiki do DataJud (null se nao encontrar). */
    public String chavePublicada() {
        return chaveNaPagina(Json.pagina(WIKI));
    }

    /** Procura a chave depois do trecho "APIKey atual" (a pagina tambem mostra exemplos do formato). */
    static String chaveNaPagina(String html) {
        if (html == null) return null;
        String texto = org.springframework.web.util.HtmlUtils.htmlUnescape(html.replaceAll("<[^>]*>", " ")).replaceAll("\\s+", " ");
        int inicio = texto.indexOf("APIKey atual");
        var m = CHAVE_NA_WIKI.matcher(texto);
        return m.find(Math.max(inicio, 0)) ? m.group(1) : null;
    }

    /** Movimentos do processo em todos os graus encontrados. Lista vazia se o tribunal nao tem o processo. */
    public List<Movimento> movimentos(String digitos, String chave) {
        String tribunal = tribunal(digitos);
        if (tribunal == null) return List.of();
        String corpo = "{\"query\":{\"match\":{\"numeroProcesso\":\"" + digitos + "\"}},\"size\":10}";
        JsonNode r;
        try {
            r = Json.enviar(Json.para(URL.formatted(tribunal))
                    .header("Authorization", "APIKey " + chave)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(corpo)));
        } catch (Json.Falha e) {
            if (e.status == 401 || e.status == 403) throw new ChaveRecusada();
            throw e;
        }
        var lista = new ArrayList<Movimento>();
        for (JsonNode hit : r.path("hits").path("hits")) {
            for (JsonNode m : hit.path("_source").path("movimentos")) {
                LocalDateTime quando = data(Json.txt(m, "dataHora"));
                String nome = Json.txt(m, "nome");
                if (quando == null || nome == null) continue;
                Integer codigo = m.hasNonNull("codigo") ? m.get("codigo").asInt() : null;
                lista.add(new Movimento(quando, codigo, nome, complemento(m.path("complementosTabelados"))));
            }
        }
        return lista;
    }

    /** "Tipo: valor" de cada complemento, ex.: "tipo de conclusão: Despacho". */
    private static String complemento(JsonNode lista) {
        var partes = new ArrayList<String>();
        for (JsonNode c : lista) {
            String nome = Json.txt(c, "nome");
            String desc = Json.txt(c, "descricao");
            if (nome == null) continue;
            partes.add(desc == null ? nome : desc.replace('_', ' ') + ": " + nome);
        }
        return partes.isEmpty() ? null : String.join(" · ", partes);
    }

    /** Aceita "2024-03-05T14:20:00.000Z" e "2024-03-05T14:20:00" (sem fuso = horario de Brasilia). */
    static LocalDateTime data(String s) {
        if (s == null) return null;
        if (s.matches("\\d{14}")) { // alguns tribunais mandam 20190712101601
            s = s.substring(0, 4) + "-" + s.substring(4, 6) + "-" + s.substring(6, 8) + "T"
                    + s.substring(8, 10) + ":" + s.substring(10, 12) + ":" + s.substring(12, 14);
        }
        try {
            return OffsetDateTime.parse(s).atZoneSameInstant(ZoneId.of("America/Sao_Paulo")).toLocalDateTime();
        } catch (DateTimeParseException e) {
            try {
                return LocalDateTime.parse(s.length() > 19 ? s.substring(0, 19) : s);
            } catch (DateTimeParseException e2) {
                return null;
            }
        }
    }
}
