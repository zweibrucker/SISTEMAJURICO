package br.com.projetoadv.tribunal;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/** Chamadas HTTP com resposta JSON usadas pelos clientes do DJEN e do DataJud. */
final class Json {

    static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private Json() {}

    /** Erro de comunicacao com o tribunal; {@code status} = codigo HTTP (0 se nem respondeu). */
    static class Falha extends RuntimeException {
        final int status;
        Falha(int status, String mensagem) {
            super(mensagem);
            this.status = status;
        }
    }

    static JsonNode enviar(HttpRequest.Builder req) {
        try {
            var r = HTTP.send(req.timeout(Duration.ofSeconds(40)).header("Accept", "application/json").build(),
                    HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() / 100 != 2) throw new Falha(r.statusCode(), "O serviço respondeu com erro " + r.statusCode() + ".");
            return MAPPER.readTree(r.body());
        } catch (java.io.IOException e) {
            throw new Falha(0, "Sem conexão com o serviço (" + e.getClass().getSimpleName() + ").");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Falha(0, "Consulta interrompida.");
        }
    }

    /** Pagina de texto/HTML (ex.: a wiki do CNJ com a chave publica do DataJud). */
    static String pagina(String url) {
        try {
            var r = HTTP.send(para(url).timeout(Duration.ofSeconds(30)).GET().build(), HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() / 100 != 2) throw new Falha(r.statusCode(), "A página respondeu com erro " + r.statusCode() + ".");
            return r.body();
        } catch (java.io.IOException e) {
            throw new Falha(0, "Sem conexão com a página (" + e.getClass().getSimpleName() + ").");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Falha(0, "Consulta interrompida.");
        }
    }

    static HttpRequest.Builder para(String url) {
        return HttpRequest.newBuilder(URI.create(url)).header("User-Agent", "Jura/1.0");
    }

    /** Texto do campo (null se ausente ou nulo). */
    static String txt(JsonNode n, String campo) {
        JsonNode v = n.get(campo);
        if (v == null || v.isNull()) return null;
        String s = v.isValueNode() ? v.asString() : v.toString();
        return s.isBlank() ? null : s.trim();
    }
}
