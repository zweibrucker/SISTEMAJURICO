package br.com.projetoadv.repository;

import br.com.projetoadv.model.Calculo;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CalculoRepository extends JpaRepository<Calculo, Long> {
    List<Calculo> findByClienteIdOrderByCriadoEmDesc(Long clienteId);
}
