package br.com.projetoadv.repository;

import br.com.projetoadv.model.Lancamento;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LancamentoRepository extends JpaRepository<Lancamento, Long> {
    List<Lancamento> findByClienteIdOrderByVencimentoAsc(Long clienteId);
    List<Lancamento> findByProcessoIdOrderByVencimentoAsc(Long processoId);
    List<Lancamento> findByContratoIdOrderByVencimentoAsc(Long contratoId);
}
