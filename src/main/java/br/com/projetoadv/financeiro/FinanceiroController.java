package br.com.projetoadv.financeiro;

import br.com.projetoadv.cliente.Vinculos;
import br.com.projetoadv.model.Cliente;
import br.com.projetoadv.model.Lancamento;
import br.com.projetoadv.model.Usuario;
import br.com.projetoadv.repository.LancamentoRepository;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.function.Predicate;
import java.util.List;
import lombok.RequiredArgsConstructor;

import static br.com.projetoadv.cliente.Vinculos.texto;
import static br.com.projetoadv.config.Erro.*;

/** Financeiro do cliente: entradas e saidas (por processo ou gerais), pagas ou pendentes, e dados bancarios. */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/clientes/{clienteId}")
public class FinanceiroController {

    public record LancamentoRequest(
            @NotNull(message = "Informe se é entrada ou saída") Lancamento.Tipo tipo,
            @NotNull(message = "Informe a categoria") Lancamento.Categoria categoria,
            @NotBlank(message = "Informe a descrição") @Size(max = 200) String descricao,
            @NotNull(message = "Informe o valor") @DecimalMin(value = "0.01", message = "O valor deve ser maior que zero") BigDecimal valor,
            @NotNull(message = "Informe o vencimento") LocalDate vencimento,
            LocalDate pagoEm,
            @Size(max = 200) String conta,
            Long processoId) {}

    public record PagamentoRequest(LocalDate pagoEm) {}

    public record Resumo(BigDecimal entradasRecebidas, BigDecimal entradasPendentes, BigDecimal entradasAtrasadas,
                         BigDecimal saidasPagas, BigDecimal saidasPendentes,
                         BigDecimal saldoRealizado, BigDecimal saldoPrevisto) {}

    public record ContaBancaria(String banco, String agencia, String conta, String tipoConta, String pix) {
        static ContaBancaria de(Cliente c) {
            return new ContaBancaria(c.getBanco(), c.getAgencia(), c.getConta(), c.getTipoConta(), c.getPix());
        }
    }

    public record Financeiro(Resumo resumo, ContaBancaria contaBancaria, List<LancamentoDto> lancamentos) {}

    private final LancamentoRepository lancamentos;
    private final Vinculos vinculos;

    @GetMapping("/financeiro")
    @Transactional(readOnly = true)
    public Financeiro financeiro(@PathVariable Long clienteId) {
        var cliente = vinculos.cliente(clienteId);
        var lista = lancamentos.findByClienteIdOrderByVencimentoAsc(clienteId);

        Predicate<Lancamento> entrada = l -> l.getTipo() == Lancamento.Tipo.ENTRADA;
        Predicate<Lancamento> pago = l -> l.getPagoEm() != null;
        Predicate<Lancamento> atrasado = l -> "ATRASADO".equals(l.getSituacao());

        BigDecimal entRec = soma(lista, entrada.and(pago));
        BigDecimal entPend = soma(lista, entrada.and(pago.negate()));
        BigDecimal entAtr = soma(lista, entrada.and(atrasado));
        BigDecimal saiPag = soma(lista, entrada.negate().and(pago));
        BigDecimal saiPend = soma(lista, entrada.negate().and(pago.negate()));
        var resumo = new Resumo(entRec, entPend, entAtr, saiPag, saiPend,
                entRec.subtract(saiPag), entRec.add(entPend).subtract(saiPag).subtract(saiPend));

        return new Financeiro(resumo, ContaBancaria.de(cliente), lista.stream().map(LancamentoDto::de).toList());
    }

    @PostMapping("/lancamentos")
    @Transactional
    public LancamentoDto criar(@PathVariable Long clienteId, @Valid @RequestBody LancamentoRequest req,
                               Usuario eu) {
        var cliente = vinculos.cliente(clienteId);
        var l = new Lancamento(cliente, eu);
        aplicar(l, cliente, req);
        return LancamentoDto.de(lancamentos.save(l));
    }

    @PutMapping("/lancamentos/{id}")
    @Transactional
    public LancamentoDto atualizar(@PathVariable Long clienteId, @PathVariable Long id,
                                   @Valid @RequestBody LancamentoRequest req) {
        var l = encontrar(clienteId, id);
        aplicar(l, l.getCliente(), req);
        return LancamentoDto.de(l);
    }

    /** Marca como pago/recebido (pagoEm = data) ou volta para pendente (pagoEm = null). */
    @PatchMapping("/lancamentos/{id}/pagamento")
    @Transactional
    public LancamentoDto pagamento(@PathVariable Long clienteId, @PathVariable Long id, @RequestBody PagamentoRequest req) {
        var l = encontrar(clienteId, id);
        validarPagamento(req.pagoEm());
        l.setPagoEm(req.pagoEm());
        return LancamentoDto.de(l);
    }

    @DeleteMapping("/lancamentos/{id}")
    @Transactional
    public ResponseEntity<Void> excluir(@PathVariable Long clienteId, @PathVariable Long id) {
        lancamentos.delete(encontrar(clienteId, id));
        return ResponseEntity.noContent().build();
    }

    private void aplicar(Lancamento l, Cliente cliente, LancamentoRequest r) {
        validarPagamento(r.pagoEm());
        l.setTipo(r.tipo());
        l.setCategoria(r.categoria());
        l.setDescricao(r.descricao().trim());
        l.setValor(r.valor().setScale(2, RoundingMode.HALF_UP));
        l.setVencimento(r.vencimento());
        l.setPagoEm(r.pagoEm());
        l.setConta(texto(r.conta()));
        l.setProcesso(vinculos.processoDoCliente(r.processoId(), cliente));
    }

    private static void validarPagamento(LocalDate pagoEm) {
        if (pagoEm != null && pagoEm.isAfter(LocalDate.now())) {
            throw invalido("A data de pagamento não pode estar no futuro.");
        }
    }

    private Lancamento encontrar(Long clienteId, Long id) {
        return lancamentos.findById(id)
                .filter(l -> l.getCliente().getId().equals(clienteId))
                .orElseThrow(() -> naoEncontrado("Lançamento não encontrado."));
    }

    private static BigDecimal soma(List<Lancamento> lista, Predicate<Lancamento> filtro) {
        return lista.stream().filter(filtro).map(Lancamento::getValor)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
    }
}
