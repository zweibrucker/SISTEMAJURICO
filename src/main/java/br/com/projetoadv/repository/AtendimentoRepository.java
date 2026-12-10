package br.com.projetoadv.repository;

import br.com.projetoadv.model.Atendimento;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AtendimentoRepository extends JpaRepository<Atendimento, Long> {
    List<Atendimento> findByClienteIdOrderByDataDesc(Long clienteId);
    long countByClienteId(Long clienteId);
}
