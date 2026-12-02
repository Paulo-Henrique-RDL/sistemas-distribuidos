package br.edu.ifgoiano.contaspagar;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Microsservico de contas a pagar.
 *
 * Dono da tabela conta_pagar. Depende do servico de cadastros para confirmar
 * fornecedor, categoria e forma de pagamento no momento de gravar.
 */
@SpringBootApplication
public class ContasPagarServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(ContasPagarServiceApplication.class, args);
    }
}
