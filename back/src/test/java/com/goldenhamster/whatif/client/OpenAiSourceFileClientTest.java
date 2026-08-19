package com.goldenhamster.whatif.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

import com.goldenhamster.whatif.config.OpenAiProperties;
import com.goldenhamster.whatif.support.TestTags;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Tag(TestTags.UNIT)
class OpenAiSourceFileClientTest {

    private MockRestServiceServer server;
    private OpenAiSourceFileClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.openai.com");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new OpenAiSourceFileClient(
                builder.build(),
                new OpenAiProperties(
                        "https://api.openai.com",
                        "test-api-key",
                        "gpt-5-mini",
                        true,
                        List.of("vs_test"),
                        8,
                        Duration.ofSeconds(1),
                        Duration.ofSeconds(1)
                )
        );
    }

    @Test
    void OpenAI_Files_API에서_Markdown_원문을_가져온다() {
        server.expect(requestTo("https://api.openai.com/v1/files/file_strategy/content"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("# 전략\n\n본문", MediaType.TEXT_PLAIN));

        String content = client.getContent("file_strategy");

        assertThat(content).isEqualTo("# 전략\n\n본문");
        server.verify();
    }

    @Test
    void 원본_파일_응답이_비어_있으면_Vector_Store의_파싱된_본문을_가져온다() {
        server.expect(requestTo("https://api.openai.com/v1/files/file_strategy/content"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(new byte[0], MediaType.APPLICATION_OCTET_STREAM));
        server.expect(requestTo(
                        "https://api.openai.com/v1/vector_stores/vs_test/files/file_strategy/content"
                ))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        """
                                {
                                  "file_id": "file_strategy",
                                  "filename": "strategy.md",
                                  "data": [
                                    {"text": "# 전략"},
                                    {"type": "text", "text": "본문"}
                                  ]
                                }
                                """,
                        MediaType.APPLICATION_JSON
                ));

        String content = client.getContent("file_strategy");

        assertThat(content).isEqualTo("# 전략\n\n본문");
        server.verify();
    }

    @Test
    void 원본_파일_조회가_실패해도_Vector_Store의_파싱된_본문을_가져온다() {
        server.expect(requestTo("https://api.openai.com/v1/files/file_strategy/content"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo(
                        "https://api.openai.com/v1/vector_stores/vs_test/files/file_strategy/content"
                ))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        """
                                {
                                  "content": [
                                    {"type": "text", "text": "# 전략 본문"}
                                  ]
                                }
                                """,
                        MediaType.APPLICATION_JSON
                ));

        String content = client.getContent("file_strategy");

        assertThat(content).isEqualTo("# 전략 본문");
        server.verify();
    }
}
