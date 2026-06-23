package com.goldenhamster.whatif.client;

import com.fasterxml.jackson.annotation.JsonProperty;

record OpenAiRequest(
        String model,
        String instructions,
        String input,
        @JsonProperty("store") boolean store
) {

    static OpenAiRequest of(String model, String instructions, String input, boolean store) {
        return new OpenAiRequest(model, instructions, input, store);
    }
}
