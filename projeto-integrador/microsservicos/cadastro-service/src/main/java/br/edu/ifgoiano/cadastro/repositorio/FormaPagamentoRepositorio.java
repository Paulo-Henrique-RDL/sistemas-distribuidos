package br.edu.ifgoiano.cadastro.repositorio;

import br.edu.ifgoiano.cadastro.modelo.FormaPagamento;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FormaPagamentoRepositorio extends JpaRepository<FormaPagamento, Long> {

    boolean existsByNomeIgnoreCase(String nome);

    boolean existsByNomeIgnoreCaseAndIdNot(String nome, Long id);
}
