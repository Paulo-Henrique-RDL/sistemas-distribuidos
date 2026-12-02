package br.edu.ifgoiano.contasreceber.integracao;

import br.edu.ifgoiano.contasreceber.excecao.RecursoNaoEncontradoException;
import br.edu.ifgoiano.contasreceber.excecao.ServicoIndisponivelException;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Toda a conversa com o servico de cadastros passa por aqui.
 *
 * No monolito, o ContaReceberServico chamava o PessoaServico direto, uma chamada
 * de metodo que nunca falhava por rede. Agora a pessoa mora em outro processo,
 * e a chamada pode demorar, falhar ou nao ter resposta. Concentrar isso numa
 * classe deixa o servico de contas dependendo de metodos Java, e nao de URLs:
 * trocar endereco ou protocolo mexe so aqui.
 */
@Component
public class CadastroClient {

    private final RestClient restClient;

    public CadastroClient(RestClient.Builder builder,
                          @Value("${servicos.cadastro.url}") String url,
                          @Value("${servicos.timeout-segundos}") int timeoutSegundos) {
        // Limite de espera explicito. Sem ele, se o cadastro travar, cada
        // requisicao de conta fica presa esperando, as threads se esgotam e este
        // servico para junto. E assim que uma falha se espalha.
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(Duration.ofSeconds(timeoutSegundos));
        fabrica.setReadTimeout(Duration.ofSeconds(timeoutSegundos));

        this.restClient = builder.baseUrl(url).requestFactory(fabrica).build();
    }

    public Cadastro buscarPessoa(Long id) {
        return buscar("/api/pessoas/{id}", "Pessoa", id);
    }

    public Cadastro buscarCategoria(Long id) {
        return buscar("/api/categorias/{id}", "Categoria", id);
    }

    public Cadastro buscarFormaPagamento(Long id) {
        return buscar("/api/formas-pagamento/{id}", "Forma de pagamento", id);
    }

    /**
     * Separa os dois tipos de falha, que significam coisas diferentes:
     * o cadastro respondeu que o registro nao existe (404, erro de quem chamou)
     * ou o cadastro nao respondeu (503, problema de infraestrutura).
     */
    private Cadastro buscar(String caminho, String recurso, Long id) {
        try {
            return restClient.get()
                    .uri(caminho, id)
                    .retrieve()
                    .onStatus(status -> status.value() == 404, (requisicao, resposta) -> {
                        throw RecursoNaoEncontradoException.de(recurso, id);
                    })
                    .body(Cadastro.class);

        } catch (RestClientException e) {
            // Conexao recusada, tempo esgotado ou erro 5xx do outro lado.
            throw new ServicoIndisponivelException("cadastro-service", e);
        }
    }

    /**
     * So os campos que as contas usam. Os tres cadastros respondem com id, nome
     * e ativo, entao um formato atende os tres; o resto da resposta e ignorado.
     */
    public record Cadastro(Long id, String nome, boolean ativo) {
    }
}
