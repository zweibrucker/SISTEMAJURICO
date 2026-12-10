package br.com.projetoadv.alerta;

import br.com.projetoadv.alerta.AlertaService.Alerta;
import br.com.projetoadv.cliente.Vinculos;
import br.com.projetoadv.model.Usuario;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;

import static br.com.projetoadv.config.Erro.*;

/** Aba Alertas: tudo o que esta vencido ou vence nos proximos dias. */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/alertas")
public class AlertaController {

    /** Alerta + se e da pessoa logada (para a visao "Meus alertas"). */
    public record AlertaDto(Alerta alerta, boolean meu) {}

    private final AlertaService servico;
    private final Vinculos vinculos;

    /** ?dias=7 (padrao): janela dos proximos dias. Os vencidos sempre aparecem. */
    @GetMapping
    @Transactional(readOnly = true)
    public List<AlertaDto> listar(@RequestParam(defaultValue = "7") int dias, Usuario eu) {
        if (dias < 0 || dias > 90) throw invalido("Informe de 0 a 90 dias.");
        return servico.listar(dias).stream().map(a -> new AlertaDto(a, AlertaService.meu(a, eu))).toList();
    }

    /** Numero do menu: meus alertas vencidos ou de hoje. */
    @GetMapping("/contagem")
    @Transactional(readOnly = true)
    public Map<String, Long> contagem(Usuario eu) {
        long urgentes = AlertaService.urgentes(servico.listar(0)).filter(a -> AlertaService.meu(a, eu)).count();
        return Map.of("urgentes", urgentes);
    }
}
