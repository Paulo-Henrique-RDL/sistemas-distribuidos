package br.edu.ifgoiano.relatorio.excecao;

import java.util.List;

/**
 * Um servico de que este depende nao respondeu. Vira 503: a causa e
 * indisponibilidade temporaria de outro processo, nao defeito deste.
 */
public class ServicoIndisponivelException extends RuntimeException {

    private final String servico;

    public ServicoIndisponivelException(String servico, Throwable causa) {
        super("O servico " + servico + " nao respondeu. Tente novamente em instantes.", causa);
        this.servico = servico;
    }

    private ServicoIndisponivelException(List<String> servicos) {
        super("Os servicos " + String.join(" e ", servicos) + " nao responderam. Tente novamente em instantes.");
        this.servico = String.join(", ", servicos);
    }

    /** Nenhuma das dependencias respondeu. */
    public static ServicoIndisponivelException todos(List<String> servicos) {
        return new ServicoIndisponivelException(servicos);
    }

    public String getServico() {
        return servico;
    }
}
