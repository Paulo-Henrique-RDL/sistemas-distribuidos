package br.edu.ifgoiano.relatorio.integracao;

import br.edu.ifgoiano.relatorio.excecao.ServicoIndisponivelException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Cliente HTTP do endpoint de totais de um servico de contas.
 *
 * Os dois servicos de contas expoem o mesmo contrato (GET .../totais), entao
 * uma classe atende os dois: o IntegracaoConfig cria uma instancia apontando
 * para contas a pagar e outra para contas a receber.
 */
public class ContasClient {

    private final String nomeDoServico;
    private final String caminho;
    private final RestClient restClient;

    public ContasClient(RestClient.Builder builder, String nomeDoServico, String url, String caminho,
                        int timeoutSegundos) {
        // Limite de espera: um servico de contas lento nao pode prender o relatorio.
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(Duration.ofSeconds(timeoutSegundos));
        fabrica.setReadTimeout(Duration.ofSeconds(timeoutSegundos));

        this.nomeDoServico = nomeDoServico;
        this.caminho = caminho;
        this.restClient = builder.baseUrl(url).requestFactory(fabrica).build();
    }

    public String getNomeDoServico() {
        return nomeDoServico;
    }

    public Totais buscarTotais(LocalDate de, LocalDate ate) {
        try {
            return restClient.get()
                    .uri(uri -> uri.path(caminho)
                            .queryParamIfPresent("de", Optional.ofNullable(de))
                            .queryParamIfPresent("ate", Optional.ofNullable(ate))
                            .build())
                    .retrieve()
                    .body(Totais.class);
        } catch (RestClientException e) {
            throw new ServicoIndisponivelException(nomeDoServico, e);
        }
    }
}
