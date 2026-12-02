package br.edu.ifgoiano.contasreceber.excecao;

/**
 * Dado de entrada invalido que nao passa pelo Bean Validation, como um
 * cabecalho. Vira 400: o cliente precisa corrigir o que mandou.
 */
public class RequisicaoInvalidaException extends RuntimeException {

    public RequisicaoInvalidaException(String mensagem) {
        super(mensagem);
    }
}
