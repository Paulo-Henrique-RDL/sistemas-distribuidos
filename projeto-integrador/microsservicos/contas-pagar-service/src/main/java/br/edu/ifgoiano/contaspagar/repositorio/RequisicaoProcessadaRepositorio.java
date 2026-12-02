package br.edu.ifgoiano.contaspagar.repositorio;

import br.edu.ifgoiano.contaspagar.modelo.RequisicaoProcessada;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RequisicaoProcessadaRepositorio extends JpaRepository<RequisicaoProcessada, String> {
}
