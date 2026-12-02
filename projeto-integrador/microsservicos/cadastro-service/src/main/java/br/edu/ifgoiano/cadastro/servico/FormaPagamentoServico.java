package br.edu.ifgoiano.cadastro.servico;

import br.edu.ifgoiano.cadastro.dto.FormaPagamentoDto;
import br.edu.ifgoiano.cadastro.excecao.RecursoNaoEncontradoException;
import br.edu.ifgoiano.cadastro.excecao.RegraDeNegocioException;
import br.edu.ifgoiano.cadastro.modelo.FormaPagamento;
import br.edu.ifgoiano.cadastro.repositorio.FormaPagamentoRepositorio;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Regras de forma de pagamento. Mesma decisao da pessoa: excluir e inativar. */
@Service
public class FormaPagamentoServico {

    private final FormaPagamentoRepositorio formaPagamentoRepositorio;

    public FormaPagamentoServico(FormaPagamentoRepositorio formaPagamentoRepositorio) {
        this.formaPagamentoRepositorio = formaPagamentoRepositorio;
    }

    @Transactional
    public FormaPagamentoDto.Resposta criar(FormaPagamentoDto.Requisicao requisicao) {
        if (formaPagamentoRepositorio.existsByNomeIgnoreCase(requisicao.nome())) {
            throw new RegraDeNegocioException("Ja existe a forma de pagamento " + requisicao.nome() + ".");
        }

        return FormaPagamentoDto.Resposta.de(formaPagamentoRepositorio.save(new FormaPagamento(requisicao.nome())));
    }

    @Transactional(readOnly = true)
    public Page<FormaPagamentoDto.Resposta> listar(Pageable paginacao) {
        return formaPagamentoRepositorio.findAll(paginacao).map(FormaPagamentoDto.Resposta::de);
    }

    @Transactional(readOnly = true)
    public FormaPagamentoDto.Resposta buscarPorId(Long id) {
        return FormaPagamentoDto.Resposta.de(buscarEntidade(id));
    }

    @Transactional
    public FormaPagamentoDto.Resposta atualizar(Long id, FormaPagamentoDto.Requisicao requisicao) {
        FormaPagamento forma = buscarEntidade(id);

        if (formaPagamentoRepositorio.existsByNomeIgnoreCaseAndIdNot(requisicao.nome(), id)) {
            throw new RegraDeNegocioException("O nome " + requisicao.nome() + " ja pertence a outra forma de pagamento.");
        }

        forma.setNome(requisicao.nome());
        return FormaPagamentoDto.Resposta.de(forma);
    }

    @Transactional
    public void excluir(Long id) {
        FormaPagamento forma = buscarEntidade(id);

        if (!forma.isAtivo()) {
            throw new RegraDeNegocioException("A forma de pagamento ja esta inativa.");
        }

        forma.inativar();
    }

    private FormaPagamento buscarEntidade(Long id) {
        return formaPagamentoRepositorio.findById(id)
                .orElseThrow(() -> RecursoNaoEncontradoException.de("Forma de pagamento", id));
    }
}
