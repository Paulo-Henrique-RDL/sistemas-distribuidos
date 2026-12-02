package br.edu.ifgoiano.contasreceber.repositorio;

import br.edu.ifgoiano.contasreceber.modelo.RequisicaoProcessada;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RequisicaoProcessadaRepositorio extends JpaRepository<RequisicaoProcessada, String> {
}
