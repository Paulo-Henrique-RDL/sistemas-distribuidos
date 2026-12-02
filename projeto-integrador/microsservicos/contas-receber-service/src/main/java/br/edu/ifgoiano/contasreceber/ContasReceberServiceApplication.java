package br.edu.ifgoiano.contasreceber;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Microsservico de contas a receber.
 *
 * Dono da tabela conta_receber. Depende do servico de cadastros para confirmar
 * cliente, categoria e forma de pagamento no momento de gravar.
 */
@SpringBootApplication
public class ContasReceberServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(ContasReceberServiceApplication.class, args);
    }
}
