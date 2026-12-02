package br.edu.ifgoiano.cadastro;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Microsservico de cadastros: pessoas, categorias e formas de pagamento.
 *
 * E o unico dono dessas tabelas. Os servicos de contas nao leem este banco:
 * quando precisam saber se um fornecedor existe, perguntam a este servico
 * pela API.
 */
@SpringBootApplication
public class CadastroServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(CadastroServiceApplication.class, args);
    }
}
