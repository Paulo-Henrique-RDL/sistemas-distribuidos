package br.edu.ifgoiano.relatorio;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Microsservico de relatorios financeiros.
 *
 * Nao tem banco: nao e dono de nenhum dado. Monta o resumo financeiro
 * perguntando os totais aos servicos de contas a pagar e de contas a receber
 * e juntando as duas respostas.
 */
@SpringBootApplication
public class RelatorioServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(RelatorioServiceApplication.class, args);
    }
}
