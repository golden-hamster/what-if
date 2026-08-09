package com.goldenhamster.whatif.client;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.goldenhamster.whatif.dto.ai.AiReportRetrievalContext;
import java.time.ZoneOffset;
import java.util.List;

record OpenAiRequest(
        String model,
        String instructions,
        String input,
        @JsonProperty("store") boolean store,
        TextConfiguration text,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) List<FileSearchTool> tools,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        @JsonProperty("tool_choice") String toolChoice,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) List<String> include
) {

    static OpenAiRequest of(String model, String instructions, String input, boolean store) {
        return new OpenAiRequest(model, instructions, input, store, structuredText(), List.of(), null, List.of());
    }

    static OpenAiRequest withFileSearch(
            String model,
            String instructions,
            String input,
            boolean store,
            List<String> vectorStoreIds,
            int maxResults,
            AiReportRetrievalContext retrievalContext
    ) {
        return new OpenAiRequest(
                model,
                instructions,
                input,
                store,
                structuredText(),
                List.of(new FileSearchTool(
                        "file_search",
                        vectorStoreIds,
                        maxResults,
                        buildFilter(retrievalContext)
                )),
                "required",
                List.of("file_search_call.results")
        );
    }

    private static TextConfiguration structuredText() {
        return new TextConfiguration(new JsonSchemaFormat(
                "json_schema",
                "whatif_ai_report",
                true,
                AiReportJsonSchema.schema()
        ));
    }

    record TextConfiguration(JsonSchemaFormat format) {
    }

    record JsonSchemaFormat(String type, String name, boolean strict, Object schema) {
    }

    private static AttributeFilter buildFilter(AiReportRetrievalContext context) {
        AttributeFilter staticDocuments = new AttributeFilter(
                "in",
                "document_type",
                List.of("guidance", "strategy", "original"),
                null
        );
        if (context == null) {
            return staticDocuments;
        }

        AttributeFilter events = new AttributeFilter(
                "and",
                null,
                null,
                List.of(
                        new AttributeFilter("eq", "document_type", "event", null),
                        new AttributeFilter("eq", "symbol", context.assetSymbol(), null),
                        new AttributeFilter(
                                "gte",
                                "published_at",
                                context.startTime().toLocalDate().atStartOfDay().toEpochSecond(ZoneOffset.UTC),
                                null
                        ),
                        new AttributeFilter(
                                "lt",
                                "published_at",
                                context.endTime().toLocalDate().atStartOfDay().toEpochSecond(ZoneOffset.UTC),
                                null
                        )
                )
        );
        return new AttributeFilter("or", null, null, List.of(staticDocuments, events));
    }

    record FileSearchTool(
            String type,
            @JsonProperty("vector_store_ids") List<String> vectorStoreIds,
            @JsonProperty("max_num_results") int maxNumResults,
            AttributeFilter filters
    ) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record AttributeFilter(
            String type,
            String key,
            Object value,
            List<AttributeFilter> filters
    ) {
    }
}
