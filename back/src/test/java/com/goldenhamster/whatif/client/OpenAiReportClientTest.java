package com.goldenhamster.whatif.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.goldenhamster.whatif.config.OpenAiProperties;
import com.goldenhamster.whatif.dto.ai.AiReportPrompt;
import com.goldenhamster.whatif.exception.ai.AiReportClientException;
import java.net.SocketTimeoutException;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class OpenAiReportClientTest {

    private MockRestServiceServer server;
    private OpenAiReportClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder()
                .baseUrl("https://api.openai.com")
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer test-openai-api-key")
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);
        server = MockRestServiceServer.bindTo(builder).build();
        client = new OpenAiReportClient(
                builder.build(),
                new OpenAiProperties(
                        "https://api.openai.com",
                        "test-openai-api-key",
                        "gpt-5-mini",
                        true,
                        Duration.ofSeconds(1),
                        Duration.ofSeconds(1)
                )
        );
    }

    @Test
    void responses_api에_prompt를_전송하고_응답_text를_반환한다() {
        server.expect(requestTo("https://api.openai.com/v1/responses"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer test-openai-api-key"))
                .andExpect(header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json("""
                        {
                          "model": "gpt-5-mini",
                          "instructions": "instructions",
                          "input": "input",
                          "store": true
                        }
                        """))
                .andRespond(withSuccess("""
                        {
                          "output_text": "AI 리포트"
                        }
                        """, MediaType.APPLICATION_JSON));

        String summary = client.generate(new AiReportPrompt("instructions", "input"));

        assertThat(summary).isEqualTo("AI 리포트");
        server.verify();
    }

    @Test
    void openai_error_message가_있으면_실패_사유에_포함한다() {
        server.expect(requestTo("https://api.openai.com/v1/responses"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("""
                                {
                                  "error": {
                                    "message": "Invalid model: gpt-5.5",
                                    "type": "invalid_request_error",
                                    "param": "model",
                                    "code": "model_not_found"
                                  }
                                }
                                """));

        assertThatThrownBy(() -> client.generate(new AiReportPrompt("instructions", "input")))
                .isInstanceOf(AiReportClientException.class)
                .hasMessage("OpenAI 요청이 실패했습니다. (400 Bad Request) Invalid model: gpt-5.5");
        server.verify();
    }

    @Test
    void openai_error_message를_읽을_수_없으면_status만_실패_사유에_포함한다() {
        server.expect(requestTo("https://api.openai.com/v1/responses"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withServerError());

        assertThatThrownBy(() -> client.generate(new AiReportPrompt("instructions", "input")))
                .isInstanceOf(AiReportClientException.class)
                .hasMessage("OpenAI 요청이 실패했습니다. (500 Internal Server Error)");
        server.verify();
    }

    @Test
    void openai_연결이_실패하면_네트워크_원인을_실패_사유에_포함한다() {
        server.expect(requestTo("https://api.openai.com/v1/responses"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(request -> {
                    throw new SocketTimeoutException("Read timed out");
                });

        assertThatThrownBy(() -> client.generate(new AiReportPrompt("instructions", "input")))
                .isInstanceOf(AiReportClientException.class)
                .hasMessage("OpenAI 연결에 실패했습니다. Read timed out");
        server.verify();
    }
}
