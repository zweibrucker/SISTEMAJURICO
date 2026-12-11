package br.com.projetoadv.financeiro;

import br.com.projetoadv.model.Lancamento;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Lancamento financeiro como o frontend recebe. Montar dentro de uma transacao. */
public record LancamentoDto(
        Long id, String tipo, String categoria, String descricao, BigDecimal valor,
        LocalDate vencimento, LocalDate pagoEm, String conta, String situacao,
        Long processoId, String processoNumero, String criadoPorNome, Long contratoId) {

    public static LancamentoDto de(Lancamento l) {
        var p = l.getProcesso();
        var u = l.getCriadoPor();
        return new LancamentoDto(
                l.getId(), l.getTipo().name(), l.getCategoria().name(), l.getDescricao(), l.getValor(),
                l.getVencimento(), l.getPagoEm(), l.getConta(), l.getSituacao(),
                p == null ? null : p.getId(), p == null ? null : p.referenciaComTipo(),
                u == null ? null : u.getNome(), l.getContrato() == null ? null : l.getContrato().getId());
    }
}
