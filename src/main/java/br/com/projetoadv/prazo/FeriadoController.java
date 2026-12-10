package br.com.projetoadv.prazo;

import br.com.projetoadv.model.Configuracao;
import br.com.projetoadv.model.Feriado;
import br.com.projetoadv.repository.ConfiguracaoRepository;
import br.com.projetoadv.repository.FeriadoRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import static br.com.projetoadv.config.Erro.*;

/**
 * Feriados e contagem de prazos em dias uteis.
 * Todos consultam; cadastrar/excluir feriado local e ligar/desligar o Carnaval: somente gestor (SecurityConfig).
 */
@RequiredArgsConstructor
@RestController
public class FeriadoController {

    public record FeriadoRequest(
            @NotNull(message = "Informe a data") LocalDate data,
            LocalDate ate,
            @NotBlank(message = "Informe a descrição") @Size(max = 200) String descricao) {}

    /** Item da lista do ano. id vazio = calculado pelo sistema (nacional ou recesso). */
    public record Item(Long id, LocalDate data, LocalDate ate, String descricao, String tipo) {}

    public record Ano(int ano, boolean carnaval, List<Item> automaticos, List<Item> locais) {}

    public record CarnavalRequest(@NotNull Boolean contar) {}

    private final CalendarioForense calendario;
    private final FeriadoRepository feriados;
    private final ConfiguracaoRepository configuracoes;

    /** Feriados do ano: nacionais + recesso (calculados) e locais (cadastrados). */
    @GetMapping("/api/feriados")
    @Transactional(readOnly = true)
    public Ano ano(@RequestParam(required = false) Integer ano) {
        int a = ano == null ? LocalDate.now().getYear() : ano;
        boolean carnaval = calendario.contaCarnaval();
        var automaticos = new ArrayList<Item>();
        automaticos.add(new Item(null, LocalDate.of(a, 1, 1), LocalDate.of(a, 1, 20), CalendarioForense.RECESSO, "RECESSO"));
        CalendarioForense.nacionais(a, carnaval).forEach((d, nome) -> automaticos.add(new Item(null, d, null, nome, "NACIONAL")));
        automaticos.add(new Item(null, LocalDate.of(a, 12, 20), LocalDate.of(a, 12, 31), CalendarioForense.RECESSO, "RECESSO"));

        var locais = feriados.findAllByOrderByDataAsc().stream()
                .filter(f -> f.getData().getYear() <= a && f.fim().getYear() >= a)
                .map(f -> new Item(f.getId(), f.getData(), f.getAte(), f.getDescricao(), "LOCAL"))
                .toList();
        return new Ano(a, carnaval, automaticos, locais);
    }

    /** Dias sem expediente no periodo (usado pela agenda). */
    @GetMapping("/api/feriados/dias")
    public List<CalendarioForense.DiaNaoUtil> dias(@RequestParam LocalDate de, @RequestParam LocalDate ate) {
        if (ate.isBefore(de) || ChronoUnit.DAYS.between(de, ate) > 400) throw invalido("Período inválido.");
        return calendario.naoUteis(de, ate);
    }

    /** Prazo em dias uteis: data + n dias uteis (n negativo conta para tras). */
    @GetMapping("/api/prazos/somar")
    public Resultado somar(@RequestParam LocalDate data, @RequestParam int dias) {
        if (Math.abs(dias) > 1000) throw invalido("Quantidade de dias inválida.");
        return new Resultado(calendario.somarDiasUteis(data, dias));
    }

    public record Resultado(LocalDate data) {}

    @PostMapping("/api/feriados")
    @Transactional
    public Item criar(@Valid @RequestBody FeriadoRequest req) {
        if (req.ate() != null && req.ate().isBefore(req.data())) throw invalido("O fim do período não pode ser antes do início.");
        var f = new Feriado();
        f.setData(req.data());
        f.setAte(req.ate() == null || req.ate().equals(req.data()) ? null : req.ate());
        f.setDescricao(req.descricao().trim());
        f = feriados.save(f);
        return new Item(f.getId(), f.getData(), f.getAte(), f.getDescricao(), "LOCAL");
    }

    @DeleteMapping("/api/feriados/{id}")
    @Transactional
    public ResponseEntity<Void> excluir(@PathVariable Long id) {
        feriados.delete(feriados.findById(id).orElseThrow(() -> naoEncontrado("Feriado não encontrado.")));
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/api/feriados/carnaval")
    @Transactional
    public Ano carnaval(@Valid @RequestBody CarnavalRequest req) {
        configuracoes.save(new Configuracao(CalendarioForense.CHAVE_CARNAVAL, req.contar().toString()));
        return ano(null);
    }
}
