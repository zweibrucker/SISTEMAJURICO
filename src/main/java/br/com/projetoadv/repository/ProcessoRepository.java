package br.com.projetoadv.repository;

import br.com.projetoadv.model.Processo;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface ProcessoRepository extends JpaRepository<Processo, Long> {

    long countByStatus(Processo.Status status);

    long countByClienteIdAndStatus(Long clienteId, Processo.Status status);

    List<Processo> findByClienteIdOrderByCriadoEmDesc(Long clienteId);

    boolean existsByNumeroAndIdNot(String numero, Long id);

    boolean existsByNumero(String numero);

    /** Prazos ate a data limite (inclui os ja vencidos). */
    List<Processo> findByStatusAndProximoPrazoLessThanEqualOrderByProximoPrazoAsc(Processo.Status status, LocalDate limite);
}
