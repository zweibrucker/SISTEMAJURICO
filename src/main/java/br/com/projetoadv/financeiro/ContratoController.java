package br.com.projetoadv.financeiro;

import br.com.projetoadv.cliente.Vinculos;
import br.com.projetoadv.model.ContratoHonorarios;
import br.com.projetoadv.model.ContratoHonorarios.Tipo;
import br.com.projetoadv.model.Lancamento;
import br.com.projetoadv.model.Usuario;
import br.com.projetoadv.repository.ContratoHonorariosRepository;
import br.com.projetoadv.repository.LancamentoRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static br.com.projetoadv.config.Erro.*;

/**
 * Contratos de honorarios do cliente. Ao criar, as parcelas (FIXO) ou mensalidades (MENSAL) entram no
 * financeiro como lancamentos de HONORARIOS; o exito e lancado quando a causa termina.
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/clientes/{clienteId}/contratos")
public class ContratoController {

    public record ContratoRequest(
            @NotNull(message = "Informe o tipo de contrato") Tipo tipo,
            @NotBlank(message = "Informe a que se refere o contrato") @Size(max = 200) String descricao,
            BigDecimal valor,
            Integer parcelas,
            LocalDate primeiroVencimento,
            BigDecimal percentualExito,
            Long processoId) {}

    public record ExitoRequest(
            @NotNull(message = "Informe o valor obtido na causa") @DecimalMin(value = "0.01", message = "O valor deve ser maior que zero") BigDecimal valorObtido,
            @NotNull(message = "Informe o vencimento") LocalDate vencimento) {}

    public record ContratoDto(Long id, String tipo, String descricao, Long processoId, String processoNumero,
                              BigDecimal valor, Integer parcelas, LocalDate primeiroVencimento, BigDecimal percentualExito,
                              BigDecimal total, BigDecimal recebido, BigDecimal aReceber, BigDecimal atrasado,
                              int lancamentos, int pagos, boolean exitoLancado) {}

    private final ContratoHonorariosRepository contratos;
    private final LancamentoRepository lancamentos;
    private final Vinculos vinculos;

    @GetMapping
    @Transactional(readOnly = true)
    public List<ContratoDto> listar(@PathVariable Long clienteId) {
        vinculos.cliente(clienteId);
        return contratos.findByClienteIdOrderByCriadoEmDesc(clienteId).stream().map(this::dto).toList();
    }

    @PostMapping
    @Transactional
    public ContratoDto criar(@PathVariable Long clienteId, @Valid @RequestBody ContratoRequest r, Usuario eu) {
        var cliente = vinculos.cliente(clienteId);
        var c = new ContratoHonorarios();
        c.setCliente(cliente);
        c.setProcesso(vinculos.processoDoCliente(r.processoId(), cliente));
        c.setTipo(r.tipo());
        c.setDescricao(r.descricao().trim());
        c.setCriadoPor(eu);

        if (r.percentualExito() != null) {
            if (r.percentualExito().signum() <= 0 || r.percentualExito().compareTo(new BigDecimal("100")) > 0) {
                throw invalido("A porcentagem de êxito deve ser entre 0,01% e 100%.");
            }
            c.setPercentualExito(r.percentualExito().setScale(2, RoundingMode.HALF_UP));
        }
        if (r.tipo() == Tipo.EXITO) {
            if (c.getPercentualExito() == null) throw invalido("Informe a porcentagem de êxito.");
        } else {
            if (r.valor() == null || r.valor().compareTo(new BigDecimal("0.01")) < 0) {
                throw invalido(r.tipo() == Tipo.FIXO ? "Informe o valor total dos honorários." : "Informe o valor de cada mês.");
            }
            int n = r.parcelas() == null ? 1 : r.parcelas();
            if (n < 1 || n > 120) throw invalido(r.tipo() == Tipo.FIXO ? "O número de parcelas deve ser de 1 a 120." : "O número de meses deve ser de 1 a 120.");
            if (r.primeiroVencimento() == null) throw invalido("Informe o primeiro vencimento.");
            c.setValor(r.valor().setScale(2, RoundingMode.HALF_UP));
            c.setParcelas(n);
            c.setPrimeiroVencimento(r.primeiroVencimento());
        }
        contratos.save(c);
        if (r.tipo() != Tipo.EXITO) lancamentos.saveAll(parcelas(c, eu));
        return dto(c);
    }

    /** Causa encerrada: lanca os honorarios de exito (porcentagem do valor obtido). */
    @PostMapping("/{id}/exito")
    @Transactional
    public ContratoDto exito(@PathVariable Long clienteId, @PathVariable Long id, @Valid @RequestBody ExitoRequest r, Usuario eu) {
        var c = encontrar(clienteId, id);
        if (c.getPercentualExito() == null) throw invalido("Este contrato não tem honorários de êxito.");
        var valor = r.valorObtido().multiply(c.getPercentualExito()).divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
        if (valor.signum() <= 0) throw invalido("O valor dos honorários de êxito ficou zerado.");
        var l = lancamento(c, eu, "Honorários de êxito: " + c.getDescricao() + " (" + porcentagem(c.getPercentualExito())
                + " de " + moeda(r.valorObtido()) + ")", valor, r.vencimento());
        lancamentos.save(l);
        return dto(c);
    }

    /** Apaga o contrato e as parcelas ainda nao recebidas; as ja recebidas continuam no financeiro. */
    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<Void> excluir(@PathVariable Long clienteId, @PathVariable Long id) {
        var c = encontrar(clienteId, id);
        for (var l : lancamentos.findByContratoIdOrderByVencimentoAsc(c.getId())) {
            if (l.getPagoEm() == null) lancamentos.delete(l);
            else l.setContrato(null);
        }
        lancamentos.flush();
        contratos.delete(c);
        return ResponseEntity.noContent().build();
    }

    // ------------------------------------------------------------------

    /** FIXO: total dividido em n parcelas mensais (centavos que sobram vao na ultima). MENSAL: n vezes o valor. */
    static List<Lancamento> parcelas(ContratoHonorarios c, Usuario eu) {
        int n = c.getParcelas();
        var lista = new ArrayList<Lancamento>();
        BigDecimal cada = c.getTipo() == Tipo.FIXO
                ? c.getValor().divide(BigDecimal.valueOf(n), 2, RoundingMode.DOWN) : c.getValor();
        for (int i = 0; i < n; i++) {
            BigDecimal valor = cada;
            if (c.getTipo() == Tipo.FIXO && i == n - 1) valor = c.getValor().subtract(cada.multiply(BigDecimal.valueOf(n - 1)));
            String sufixo = c.getTipo() == Tipo.MENSAL ? " (mês " + (i + 1) + "/" + n + ")"
                    : n == 1 ? " (à vista)" : " (parcela " + (i + 1) + "/" + n + ")";
            lista.add(lancamento(c, eu, "Honorários: " + c.getDescricao() + sufixo, valor, c.getPrimeiroVencimento().plusMonths(i)));
        }
        return lista;
    }

    private static Lancamento lancamento(ContratoHonorarios c, Usuario eu, String descricao, BigDecimal valor, LocalDate vencimento) {
        var l = new Lancamento(c.getCliente(), eu);
        l.setTipo(Lancamento.Tipo.ENTRADA);
        l.setCategoria(Lancamento.Categoria.HONORARIOS);
        l.setDescricao(descricao.length() > 200 ? descricao.substring(0, 199) + "…" : descricao);
        l.setValor(valor);
        l.setVencimento(vencimento);
        l.setProcesso(c.getProcesso());
        l.setContrato(c);
        return l;
    }

    private ContratoDto dto(ContratoHonorarios c) {
        var lista = c.getId() == null ? List.<Lancamento>of() : lancamentos.findByContratoIdOrderByVencimentoAsc(c.getId());
        BigDecimal total = BigDecimal.ZERO, recebido = BigDecimal.ZERO, atrasado = BigDecimal.ZERO;
        int pagos = 0;
        boolean exito = false;
        for (var l : lista) {
            total = total.add(l.getValor());
            if (l.getPagoEm() != null) { recebido = recebido.add(l.getValor()); pagos++; }
            else if ("ATRASADO".equals(l.getSituacao())) atrasado = atrasado.add(l.getValor());
            if (l.getDescricao().startsWith("Honorários de êxito")) exito = true;
        }
        var p = c.getProcesso();
        return new ContratoDto(c.getId(), c.getTipo().name(), c.getDescricao(), p == null ? null : p.getId(),
                p == null ? null : p.referenciaComTipo(), c.getValor(), c.getParcelas(), c.getPrimeiroVencimento(), c.getPercentualExito(),
                total, recebido, total.subtract(recebido), atrasado, lista.size(), pagos, exito);
    }

    private ContratoHonorarios encontrar(Long clienteId, Long id) {
        return contratos.findById(id).filter(c -> c.getCliente().getId().equals(clienteId))
                .orElseThrow(() -> naoEncontrado("Contrato não encontrado."));
    }

    private static String porcentagem(BigDecimal p) {
        return p.stripTrailingZeros().toPlainString().replace('.', ',') + "%";
    }

    private static String moeda(BigDecimal v) {
        return java.text.NumberFormat.getCurrencyInstance(java.util.Locale.of("pt", "BR")).format(v);
    }
}
