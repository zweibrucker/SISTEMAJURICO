package br.com.projetoadv.repository;

import br.com.projetoadv.model.Processo;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface ProcessoRepository extends JpaRepository<Processo, Long> {

    long countByStatus(Processo.Status status);

    long countByClienteIdAndStatus(Long clienteId, Processo.Status status);

    List<Processo> findByClienteIdOrderByCriadoEmDesc(Long clienteId);

    boolean existsByNumeroAndIdNot(String numero, Long id);

    boolean existsByNumero(String numero);

    /** Prazos ate a data limite (inclui os ja vencidos). */
    List<Processo> findByStatusInAndProximoPrazoLessThanEqualOrderByProximoPrazoAsc(Collection<Processo.Status> status, LocalDate limite);

    long countByTipoAndStatusIn(Processo.Tipo tipo, Collection<Processo.Status> status);

    long countByTipoNotAndStatusIn(Processo.Tipo tipo, Collection<Processo.Status> status);
}
