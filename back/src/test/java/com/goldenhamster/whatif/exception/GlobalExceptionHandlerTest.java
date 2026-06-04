package com.goldenhamster.whatif.exception;

import static org.assertj.core.api.Assertions.assertThat;

import com.goldenhamster.whatif.dto.ApiResponse;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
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
}
