package com.goldenhamster.whatif.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.goldenhamster.whatif.config.OpenAiProperties;
import com.goldenhamster.whatif.dto.ai.AiReportPrompt;
import com.goldenhamster.whatif.dto.ai.AiReportResult;
import com.goldenhamster.whatif.dto.ai.AiReportRetrievalContext;
import com.goldenhamster.whatif.exception.ai.AiReportClientException;
import com.goldenhamster.whatif.support.TestTags;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Tag(TestTags.UNIT)
class OpenAiReportClientTest {

    private MockRestServiceServer server;
    private OpenAiReportClient client;
    private RestClient restClient;
    private Logger clientLogger;
    private ListAppender<ILoggingEvent> logAppender;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder()
                .baseUrl("https://api.openai.com")
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer test-openai-api-key")
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);
        server = MockRestServiceServer.bindTo(builder).build();
        restClient = builder.build();
        client = new OpenAiReportClient(
                restClient,
                new OpenAiProperties(
                        "https://api.openai.com",
                        "test-openai-api-key",
                        "gpt-5-mini",
                        true,
                        List.of(),
                        8,
                        Duration.ofSeconds(1),
                        Duration.ofSeconds(1)
                )
        );
        clientLogger = (Logger) LoggerFactory.getLogger(OpenAiReportClient.class);
        logAppender = new ListAppender<>();
        logAppender.start();
        clientLogger.addAppender(logAppender);
    }

    @AfterEach
    void tearDown() {
        clientLogger.detachAppender(logAppender);
        logAppender.stop();
    }

    @Test
    void responses_api에_prompt를_전송하고_응답_text를_반환한다() {
        server.expect(requestTo("https://api.openai.com/v1/responses"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer test-openai-api-key"))
                .andExpect(header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.text.format.type", is("json_schema")))
                .andExpect(jsonPath("$.text.format.name", is("whatif_ai_report")))
                .andExpect(jsonPath("$.text.format.strict", is(true)))
                .andExpect(jsonPath("$.text.format.schema.additionalProperties", is(false)))
                .andExpect(jsonPath("$.text.format.schema.properties.tradeEvaluations.items.additionalProperties", is(false)))
                .andExpect(content().json("""
                        {
                          "model": "gpt-5-mini",
                          "instructions": "지시",
                          "input": "입력",
                          "store": true
                        }
                        """))
                .andRespond(withSuccess("""
                        {
                          "id": "resp_test",
                          "model": "gpt-5-mini-2025-08-07",
                          "output_text": "{\\\"overallHeadline\\\":\\\"한줄\\\",\\\"overallAssessment\\\":\\\"AI 리포트\\\",\\\"tradingPatternAnalysis\\\":\\\"패턴\\\",\\\"tradeEvaluations\\\":[]}",
                          "usage": {
                            "input_tokens": 29293,
                            "input_tokens_details": {
                              "cached_tokens": 1024
                            },
                            "output_tokens": 2048,
                            "output_tokens_details": {
                              "reasoning_tokens": 512
                            },
                            "total_tokens": 31341
                          }
                        }
                        """, MediaType.APPLICATION_JSON));

        AiReportResult result = client.generate(new AiReportPrompt("지시", "입력"));

        assertThat(result.content().overallAssessment()).isEqualTo("AI 리포트");
        assertThat(result.citations()).isEmpty();
        assertThat(logAppender.list).hasSize(1);
        assertThat(structuredArguments(logAppender.list.get(0)))
                .contains(
                        "event=openai_response_completed",
                        "openai_response_id=resp_test",
                        "model=gpt-5-mini-2025-08-07",
                        "prompt_chars=4",
                        "prompt_bytes=12",
                        "input_tokens=29293",
                        "cached_tokens=1024",
                        "output_tokens=2048",
                        "reasoning_tokens=512",
                        "total_tokens=31341"
                )
                .anyMatch(argument -> argument.startsWith("duration_ms="));
        server.verify();
    }

    @Test
    void usage가_없는_응답도_리포트를_반환하고_누락된_계측값은_null로_남긴다() {
        server.expect(requestTo("https://api.openai.com/v1/responses"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("""
                        {
                          "output_text": "{\\\"overallHeadline\\\":\\\"한줄\\\",\\\"overallAssessment\\\":\\\"AI 리포트\\\",\\\"tradingPatternAnalysis\\\":\\\"패턴\\\",\\\"tradeEvaluations\\\":[]}"
                        }
                        """, MediaType.APPLICATION_JSON));

        AiReportResult result = client.generate(new AiReportPrompt("instructions", "input"));

        assertThat(result.content().overallAssessment()).isEqualTo("AI 리포트");
        assertThat(logAppender.list).hasSize(1);
        assertThat(structuredArguments(logAppender.list.get(0)))
                .contains(
                        "model=gpt-5-mini",
                        "input_tokens=null",
                        "cached_tokens=null",
                        "output_tokens=null",
                        "reasoning_tokens=null",
                        "total_tokens=null"
                );
        server.verify();
    }

    @Test
    void vector_store가_설정되면_시뮬레이션_기간으로_file_search를_요청한다() {
        client = new OpenAiReportClient(
                restClient,
                new OpenAiProperties(
                        "https://api.openai.com",
                        "test-openai-api-key",
                        "gpt-5-mini",
                        true,
                        List.of("vs_primary", "vs_secondary"),
                        6,
                        Duration.ofSeconds(1),
                        Duration.ofSeconds(1)
                )
        );
        server.expect(requestTo("https://api.openai.com/v1/responses"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("""
                        {
                          "model": "gpt-5-mini",
                          "instructions": "지시",
                          "input": "입력",
                          "store": true,
                          "tools": [{
                            "type": "file_search",
                            "vector_store_ids": ["vs_primary", "vs_secondary"],
                            "max_num_results": 6,
                            "filters": {
                              "type": "or",
                              "filters": [
                                {
                                  "type": "in",
                                  "key": "document_type",
                                  "value": ["guidance", "strategy", "original"]
                                },
                                {
                                  "type": "and",
                                  "filters": [
                                    {"type": "eq", "key": "document_type", "value": "event"},
                                    {"type": "eq", "key": "symbol", "value": "BTC"},
                                    {"type": "gte", "key": "published_at", "value": 1609459200},
                                    {"type": "lt", "key": "published_at", "value": 1609545600}
                                  ]
                                }
                              ]
                            }
                          }],
                          "tool_choice": "required",
                          "include": ["file_search_call.results"]
                        }
                        """))
                .andRespond(withSuccess("""
                        {
                          "output_text": "{\\\"overallHeadline\\\":\\\"한줄\\\",\\\"overallAssessment\\\":\\\"근거가 포함된 리포트\\\",\\\"tradingPatternAnalysis\\\":\\\"패턴\\\",\\\"tradeEvaluations\\\":[]}"
                        }
                        """, MediaType.APPLICATION_JSON));

        AiReportResult result = client.generate(new AiReportPrompt(
                "지시",
                "입력",
                new AiReportRetrievalContext(
                        "BTC",
                        LocalDateTime.of(2021, 1, 1, 12, 34),
                        LocalDateTime.of(2021, 1, 2, 18, 0)
                )
        ));

        assertThat(result.content().overallAssessment()).isEqualTo("근거가 포함된 리포트");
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

    private String[] structuredArguments(ILoggingEvent event) {
        return Arrays.stream(event.getArgumentArray())
                .map(Object::toString)
                .toArray(String[]::new);
    }
}
