package br.com.projetoadv.calculo;

import br.com.projetoadv.cliente.Vinculos;
import br.com.projetoadv.model.Calculo;
import br.com.projetoadv.model.Usuario;
import br.com.projetoadv.repository.CalculoRepository;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import lombok.RequiredArgsConstructor;

import static br.com.projetoadv.cliente.Vinculos.texto;
import static br.com.projetoadv.config.Erro.*;

/**
 * Calculos de atualizacao de valores: correcao (indice acumulado informado), juros simples ou compostos
 * pro rata (mes de 30 dias), multa e honorarios. Simular nao grava; salvar guarda a memoria de calculo.
 */
@RequiredArgsConstructor
@RestController
public class CalculoController {

    public record CalculoRequest(
            @Size(max = 200) String titulo,
            Long processoId,
            @NotNull(message = "Informe o valor base") @DecimalMin(value = "0.01", message = "Valor base inválido") BigDecimal valorBase,
            @NotNull(message = "Informe a data base") LocalDate dataBase,
            @NotNull(message = "Informe a data final") LocalDate dataFinal,
            @DecimalMin(value = "-100", message = "Correção inválida") @DecimalMax(value = "10000", message = "Correção inválida") BigDecimal correcaoPercentual,
            @DecimalMin(value = "0", message = "Juros inválidos") @DecimalMax(value = "100", message = "Juros inválidos") BigDecimal jurosMensal,
            Calculo.TipoJuros tipoJuros,
            @DecimalMin(value = "0", message = "Multa inválida") @DecimalMax(value = "100", message = "Multa inválida") BigDecimal multaPercentual,
            @DecimalMin(value = "0", message = "Honorários inválidos") @DecimalMax(value = "100", message = "Honorários inválidos") BigDecimal honorariosPercentual,
            @Size(max = 2000) String observacoes) {}

    public record Resultado(long dias, BigDecimal meses, BigDecimal valorCorrigido, BigDecimal valorJuros,
                            BigDecimal valorMulta, BigDecimal subtotal, BigDecimal valorHonorarios, BigDecimal total) {}

    public record CalculoDto(Long id, String titulo, Long processoId, String processoNumero,
                             BigDecimal valorBase, LocalDate dataBase, LocalDate dataFinal,
                             BigDecimal correcaoPercentual, BigDecimal jurosMensal, String tipoJuros,
                             BigDecimal multaPercentual, BigDecimal honorariosPercentual,
                             BigDecimal valorCorrigido, BigDecimal valorJuros, BigDecimal valorMulta,
                             BigDecimal valorHonorarios, BigDecimal total,
                             String observacoes, String criadoPorNome, LocalDateTime criadoEm) {
        static CalculoDto de(Calculo c) {
            var p = c.getProcesso();
            var u = c.getCriadoPor();
            return new CalculoDto(c.getId(), c.getTitulo(), p == null ? null : p.getId(), p == null ? null : p.referenciaComTipo(),
                    c.getValorBase(), c.getDataBase(), c.getDataFinal(),
                    c.getCorrecaoPercentual(), c.getJurosMensal(), c.getTipoJuros() == null ? null : c.getTipoJuros().name(),
                    c.getMultaPercentual(), c.getHonorariosPercentual(),
                    c.getValorCorrigido(), c.getValorJuros(), c.getValorMulta(), c.getValorHonorarios(), c.getTotal(),
                    c.getObservacoes(), u == null ? null : u.getNome(), c.getCriadoEm());
        }
    }

    private static final BigDecimal CEM = BigDecimal.valueOf(100);
    private static final MathContext MC = MathContext.DECIMAL64;

    private final CalculoRepository calculos;
    private final Vinculos vinculos;

    @PostMapping("/api/calculos/simular")
    public Resultado simular(@Valid @RequestBody CalculoRequest req) {
        return calcular(req);
    }

    @GetMapping("/api/clientes/{clienteId}/calculos")
    @Transactional(readOnly = true)
    public List<CalculoDto> listar(@PathVariable Long clienteId) {
        vinculos.cliente(clienteId);
        return calculos.findByClienteIdOrderByCriadoEmDesc(clienteId).stream().map(CalculoDto::de).toList();
    }

    @PostMapping("/api/clientes/{clienteId}/calculos")
    @Transactional
    public CalculoDto salvar(@PathVariable Long clienteId, @Valid @RequestBody CalculoRequest req,
                             Usuario eu) {
        if (texto(req.titulo()) == null) {
            throw invalido("Dê um título ao cálculo para salvá-lo.");
        }
        var cliente = vinculos.cliente(clienteId);
        var r = calcular(req);
        var c = new Calculo(cliente, eu);
        c.setProcesso(vinculos.processoDoCliente(req.processoId(), cliente));
        c.setTitulo(req.titulo().trim());
        c.setValorBase(req.valorBase().setScale(2, RoundingMode.HALF_UP));
        c.setDataBase(req.dataBase());
        c.setDataFinal(req.dataFinal());
        c.setCorrecaoPercentual(req.correcaoPercentual());
        c.setJurosMensal(req.jurosMensal());
        c.setTipoJuros(tipoJuros(req));
        c.setMultaPercentual(req.multaPercentual());
        c.setHonorariosPercentual(req.honorariosPercentual());
        c.setValorCorrigido(r.valorCorrigido());
        c.setValorJuros(r.valorJuros());
        c.setValorMulta(r.valorMulta());
        c.setValorHonorarios(r.valorHonorarios());
        c.setTotal(r.total());
        c.setObservacoes(texto(req.observacoes()));
        return CalculoDto.de(calculos.save(c));
    }

    @DeleteMapping("/api/clientes/{clienteId}/calculos/{id}")
    @Transactional
    public ResponseEntity<Void> excluir(@PathVariable Long clienteId, @PathVariable Long id) {
        var c = calculos.findById(id)
                .filter(x -> x.getCliente().getId().equals(clienteId))
                .orElseThrow(() -> naoEncontrado("Cálculo não encontrado."));
        calculos.delete(c);
        return ResponseEntity.noContent().build();
    }

    /**
     * corrigido = base x (1 + correcao%)
     * juros     = simples: corrigido x j x meses | compostos: corrigido x ((1 + j)^meses - 1)   (meses = dias / 30)
     * multa     = (corrigido + juros) x multa%
     * honorarios = (corrigido + juros + multa) x honorarios%
     */
    static Resultado calcular(CalculoRequest r) {
        if (r.dataFinal().isBefore(r.dataBase())) {
            throw invalido("A data final deve ser igual ou posterior à data base.");
        }
        long dias = ChronoUnit.DAYS.between(r.dataBase(), r.dataFinal());
        BigDecimal meses = BigDecimal.valueOf(dias).divide(BigDecimal.valueOf(30), 6, RoundingMode.HALF_UP);

        BigDecimal corrigido = r.valorBase().multiply(BigDecimal.ONE.add(pct(r.correcaoPercentual())), MC);

        BigDecimal j = pct(r.jurosMensal());
        BigDecimal juros;
        if (tipoJuros(r) == Calculo.TipoJuros.COMPOSTO) {
            double fator = Math.pow(1 + j.doubleValue(), meses.doubleValue()) - 1;
            juros = corrigido.multiply(new BigDecimal(fator, MC), MC);
        } else {
            juros = corrigido.multiply(j, MC).multiply(meses, MC);
        }

        BigDecimal multa = corrigido.add(juros).multiply(pct(r.multaPercentual()), MC);
        BigDecimal subtotal = corrigido.add(juros).add(multa);
        BigDecimal honorarios = subtotal.multiply(pct(r.honorariosPercentual()), MC);
        BigDecimal total = subtotal.add(honorarios);

        return new Resultado(dias, meses.setScale(2, RoundingMode.HALF_UP),
                rs(corrigido), rs(juros), rs(multa), rs(subtotal), rs(honorarios), rs(total));
    }

    private static Calculo.TipoJuros tipoJuros(CalculoRequest r) {
        return r.tipoJuros() == null ? Calculo.TipoJuros.SIMPLES : r.tipoJuros();
    }

    private static BigDecimal pct(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v.divide(CEM, MC);
    }

    private static BigDecimal rs(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP);
    }
}
