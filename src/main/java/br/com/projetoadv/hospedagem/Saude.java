package br.com.projetoadv.hospedagem;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

/**
 * GET /api/saude (publico): responde "ok" sem consultar o banco. Usado pela hospedagem para saber se o
 * sistema subiu e pelo "manter acordado" abaixo. Nao consulta o banco de proposito: o Neon pode desligar.
 */
@RestController
public class Saude {

    @GetMapping("/api/saude")
    public Map<String, String> saude() {
        return Map.of("situacao", "ok");
    }

    /**
     * O Render gratis desliga o sistema depois de 15 minutos sem acesso (e ai as consultas das 7h e 13h
     * nao rodam). Com jura.manter-acordado.url (o endereco publico, ex.: RENDER_EXTERNAL_URL), o proprio
     * sistema visita o seu endereco publico a cada 10 minutos. As 750 horas gratis do Render cobrem o mes.
     */
    @Component
    @ConditionalOnProperty("jura.manter-acordado.url")
    static class ManterAcordado {

        private final URI endereco;
        private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();

        ManterAcordado(@Value("${jura.manter-acordado.url}") String url) {
            this.endereco = URI.create(url.replaceAll("/+$", "") + "/api/saude");
        }

        @Scheduled(initialDelay = 60_000, fixedDelay = 600_000)
        void visitar() {
            try {
                http.send(HttpRequest.newBuilder(endereco).timeout(Duration.ofSeconds(30)).GET().build(),
                        HttpResponse.BodyHandlers.discarding());
            } catch (Exception e) {
                // proxima tentativa em 10 minutos
            }
        }
    }
}
