package cn.fanqie.pomodoro.agent;

import cn.fanqie.pomodoro.config.DeepSeekProperties;
import cn.fanqie.pomodoro.service.ApiException;
import java.net.SocketTimeoutException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

class DeepSeekLlmClientTest {
    private final DeepSeekProperties properties = new DeepSeekProperties(
            "https://api.deepseek.com", "test-key", "deepseek-chat", 45, 5, "");

    @Test
    void answersWithLocalAdviceWhenNoApiKeyIsConfigured() {
        DeepSeekLlmClient client = new DeepSeekLlmClient(
                new DeepSeekProperties(null, "", null, 0, 0, ""), RestClient.create());

        assertThat(client.chat("system", "user")).contains("DEEPSEEK_API_KEY");
    }

    @Test
    void mapsATimeoutToGatewayTimeoutInsteadOfBlockingTheRequest() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://api.deepseek.com/chat/completions"))
                .andRespond(withException(new SocketTimeoutException("Read timed out")));
        DeepSeekLlmClient client = new DeepSeekLlmClient(properties, builder.build());

        assertThatThrownBy(() -> client.chat("系统提示", "用户输入"))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).getStatus()).isEqualTo(HttpStatus.GATEWAY_TIMEOUT));
        server.verify();
    }

    @Test
    void mapsARejectedRequestToBadGateway() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://api.deepseek.com/chat/completions"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        DeepSeekLlmClient client = new DeepSeekLlmClient(properties, builder.build());

        assertThatThrownBy(() -> client.chat("系统提示", "用户输入"))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY));
        server.verify();
    }
}
