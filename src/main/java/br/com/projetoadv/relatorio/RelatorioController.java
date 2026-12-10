package br.com.projetoadv.relatorio;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import static br.com.projetoadv.config.Erro.invalido;
import static br.com.projetoadv.config.Erro.naoEncontrado;

/**
 * Relatorios: /api/relatorios/{financeiro|tarefas|processos}?de=...&ate=... (JSON para a tela)
 * e .../excel (arquivo .xlsx). O PDF e gerado pelo navegador (Imprimir > Salvar como PDF).
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/relatorios/{tipo}")
public class RelatorioController {

    private static final MediaType XLSX = MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final RelatorioService relatorios;

    @GetMapping
    public Relatorio ver(@PathVariable String tipo, @RequestParam LocalDate de, @RequestParam LocalDate ate) {
        return montar(tipo, de, ate);
    }

    @GetMapping("/excel")
    public ResponseEntity<byte[]> excel(@PathVariable String tipo, @RequestParam LocalDate de, @RequestParam LocalDate ate) {
        var r = montar(tipo, de, ate);
        var headers = new HttpHeaders();
        headers.setContentType(XLSX);
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename("relatorio-" + tipo + "-" + de + "-a-" + ate + ".xlsx", StandardCharsets.UTF_8).build());
        return ResponseEntity.ok().headers(headers).body(Planilha.gerar(r));
    }

    private Relatorio montar(String tipo, LocalDate de, LocalDate ate) {
        if (ate.isBefore(de)) throw invalido("A data final não pode ser antes da inicial.");
        if (ChronoUnit.DAYS.between(de, ate) > 366 * 5) throw invalido("Escolha um período de até 5 anos.");
        return switch (tipo) {
            case "financeiro" -> relatorios.financeiro(de, ate);
            case "tarefas" -> relatorios.tarefas(de, ate);
            case "processos" -> relatorios.processos(de, ate);
            default -> throw naoEncontrado("Relatório não encontrado.");
        };
    }
}
