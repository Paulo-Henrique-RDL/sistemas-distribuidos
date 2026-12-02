package br.edu.ifgoiano.relatorio.integracao;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/**
 * Cria os dois clientes, um para cada servico de contas. Os enderecos vem do
 * application.properties: o codigo nao sabe em que maquina cada servico roda.
 */
@Configuration
public class IntegracaoConfig {

    @Bean
    public ContasClient contasPagarClient(RestClient.Builder builder,
                                          @Value("${servicos.contas-pagar.url}") String url,
                                          @Value("${servicos.timeout-segundos}") int timeout) {
        return new ContasClient(builder, "contas-pagar-service", url, "/api/contas-pagar/totais", timeout);
    }

    @Bean
    public ContasClient contasReceberClient(RestClient.Builder builder,
                                            @Value("${servicos.contas-receber.url}") String url,
                                            @Value("${servicos.timeout-segundos}") int timeout) {
        return new ContasClient(builder, "contas-receber-service", url, "/api/contas-receber/totais", timeout);
    }
}
