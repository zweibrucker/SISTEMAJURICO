package br.com.projetoadv.repository;

import br.com.projetoadv.model.ContratoHonorarios;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ContratoHonorariosRepository extends JpaRepository<ContratoHonorarios, Long> {
    List<ContratoHonorarios> findByClienteIdOrderByCriadoEmDesc(Long clienteId);
}
