package br.com.projetoadv.repository;

import br.com.projetoadv.model.Anexo;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AnexoRepository extends JpaRepository<Anexo, Long> {
    List<Anexo> findByClienteIdOrderByEnviadoEmDesc(Long clienteId);
    List<Anexo> findByProcessoIdOrderByEnviadoEmDesc(Long processoId);
    long countByClienteId(Long clienteId);
}
