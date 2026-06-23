package com.goldenhamster.whatif.client;

import org.springframework.util.StringUtils;

record OpenAiErrorResponse(
        OpenAiError error
) {

    String extractMessage() {
        if (error == null || !StringUtils.hasText(error.message())) {
            return null;
        }
        return error.message();
    }

    record OpenAiError(
            String message,
            String type,
            String param,
            String code
    ) {
    }
}
