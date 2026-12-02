package br.edu.ifgoiano.relatorio.excecao;

/** Parametro invalido, como um periodo com a data final antes da inicial. Vira 400. */
public class RequisicaoInvalidaException extends RuntimeException {

    public RequisicaoInvalidaException(String mensagem) {
        super(mensagem);
    }
}
