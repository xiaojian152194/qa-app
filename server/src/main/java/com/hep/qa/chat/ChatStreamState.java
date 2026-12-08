package com.hep.qa.chat;

import com.fasterxml.jackson.databind.JsonNode;

import java.math.BigDecimal;

/**
 * 累积一次流式问答的结果：答案文本、引用 JSON、SFM 会话 id 与统计指标。
 *
 * <p>解析口径与前端 {@code web/src/stores/chat.ts} 保持一致：
 * <ul>
 *   <li>{@code text} 为增量 token，逐条追加；</li>
 *   <li>{@code text_citations} 为全文，只在没有收到任何增量时作为答案；</li>
 *   <li>{@code doc_citations} 取 features.doc_citations 的原始 JSON；</li>
 *   <li>{@code statistics} 记录模型与 token / 速度；</li>
 *   <li>外层 {@code status_code=ERROR} 结束并记录错误，{@code finish=true} 表示流正常结束。</li>
 * </ul>
 * </p>
 */
public class ChatStreamState {

    private final StringBuilder answer = new StringBuilder();

    private final ChatStatistics statistics = new ChatStatistics();

    private String citationsJson;

    private String serverSessionId;

    /** 是否收到过 text 增量，用于避免 text_citations 全文重复累加 */
    private boolean incremental;

    private boolean finished;

    private String errorMessage;

    /**
     * 消费一条 SFM SSE JSON。
     *
     * @return true 继续读取；false 流已结束（finish=true 或 status_code=ERROR）
     */
    public boolean consume(JsonNode root) {
        if (root == null || root.isMissingNode() || root.isNull()) {
            return !finished;
        }
        String id = text(root, "id");
        if ((serverSessionId == null || serverSessionId.isEmpty()) && !id.isEmpty()) {
            serverSessionId = id;
        }

        JsonNode message = root.path("message");
        String type = text(message, "type");
        JsonNode features = message.path("features");

        if ("text".equals(type)) {
            String content = text(message, "content");
            if (!content.isEmpty()) {
                answer.append(content);
                incremental = true;
            }
        } else if ("text_citations".equals(type)) {
            // 全文块优先用 message.content；实际网关有时只放在 features.text_citations 中
            if (!incremental) {
                String content = text(message, "content");
                if (!content.isEmpty()) {
                    answer.setLength(0);
                    answer.append(content);
                } else {
                    String citedText = joinTextCitations(features.path("text_citations"));
                    if (!citedText.isEmpty()) {
                        answer.setLength(0);
                        answer.append(citedText);
                    }
                }
            }
        } else if ("doc_citations".equals(type)) {
            JsonNode docs = features.path("doc_citations");
            if (!docs.isMissingNode() && !docs.isNull()) {
                citationsJson = docs.toString();
            }
        } else if ("statistics".equals(type)) {
            applyStatistics(features, root);
        }

        String statusCode = text(root, "status_code");
        if ("ERROR".equalsIgnoreCase(statusCode)) {
            finished = true;
            errorMessage = extractError(root, message);
        } else if (root.path("finish").asBoolean(false)) {
            finished = true;
        }
        return !finished;
    }

    private void applyStatistics(JsonNode features, JsonNode root) {
        String model = text(features, "model");
        if (model.isEmpty()) {
            model = text(root, "model");
        }
        if (!model.isEmpty()) {
            statistics.setModel(model);
        }
        statistics.setPromptTokens(integer(features, "prompt_tokens"));
        statistics.setCompletionTokens(integer(features, "completion_tokens"));
        statistics.setTotalTokens(integer(features, "total_tokens"));
        statistics.setFirstTokenRt(integer(features, "first_token_rt"));
        statistics.setTokensPerSec(decimal(features, "tokens_per_sec"));
    }

    private static String joinTextCitations(JsonNode citations) {
        if (!citations.isArray()) {
            return "";
        }
        StringBuilder joined = new StringBuilder();
        for (JsonNode citation : citations) {
            joined.append(text(citation, "text"));
        }
        return joined.toString();
    }

    private static String extractError(JsonNode root, JsonNode message) {
        String message1 = text(root, "status_msg");
        if (!message1.isEmpty()) {
            return message1;
        }
        String message2 = text(root, "error_msg");
        if (!message2.isEmpty()) {
            return message2;
        }
        String content = text(message, "content");
        if (!content.isEmpty()) {
            return content;
        }
        return "SFM 返回错误状态";
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? "" : value.asText("");
    }

    private static Integer integer(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (value.isNumber()) {
            return Integer.valueOf(value.intValue());
        }
        if (value.isTextual()) {
            try {
                return Integer.valueOf(Integer.parseInt(value.asText().trim()));
            } catch (NumberFormatException ex) {
                return null;
            }
        }
        return null;
    }

    private static BigDecimal decimal(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (value.isNumber()) {
            return BigDecimal.valueOf(value.asDouble());
        }
        if (value.isTextual()) {
            try {
                return new BigDecimal(value.asText().trim());
            } catch (NumberFormatException ex) {
                return null;
            }
        }
        return null;
    }

    public String getAnswer() {
        return answer.toString();
    }

    public ChatStatistics getStatistics() {
        return statistics;
    }

    public String getCitationsJson() {
        return citationsJson;
    }

    public String getServerSessionId() {
        return serverSessionId;
    }

    public boolean isFinished() {
        return finished;
    }

    public String getErrorMessage() {
        return errorMessage;
    }
}
