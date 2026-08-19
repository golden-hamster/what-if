package com.goldenhamster.whatif.exception;

import static org.assertj.core.api.Assertions.assertThat;

import com.goldenhamster.whatif.dto.ApiResponse;
import com.goldenhamster.whatif.exception.ai.AiReportClientException;
import com.goldenhamster.whatif.support.TestTags;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Tag(TestTags.UNIT)
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void request_parameter가_누락되면_400을_응답한다() {
        MissingServletRequestParameterException exception =
                new MissingServletRequestParameterException("cursor", "String");

        ResponseEntity<ApiResponse<Void>> response = handler.handleMissingServletRequestParameter(exception);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo(400);
        assertThat(response.getBody().message()).isEqualTo("필수 요청 파라미터가 누락되었습니다: cursor");
        assertThat(response.getBody().data()).isNull();
    }

    @Test
    void OpenAI_원문_조회가_실패하면_인증_오류가_아닌_502를_응답한다() {
        AiReportClientException exception = new AiReportClientException(
                "참고 자료 원문을 불러오지 못했습니다."
        );

        ResponseEntity<ApiResponse<Void>> response = handler.handleAiReportClient(exception);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo(502);
        assertThat(response.getBody().message()).isEqualTo("참고 자료 원문을 불러오지 못했습니다.");
    }
}
