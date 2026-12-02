package com.learn.agent.agent;

import com.anthropic.client.AnthropicClient;
import com.anthropic.models.messages.*;
import com.learn.agent.cli.Ansi;
import com.learn.agent.config.AgentConfig;
import com.learn.agent.prompt.PromptLoader;
import com.learn.agent.tool.ToolExecutionResult;
import com.learn.agent.tool.ToolExecutor;

import java.util.ArrayList;
import java.util.List;

import static com.learn.agent.config.AgentConfig.WORKDIR;

public class AgentLoop {

    /** 模型拒绝回答（stop_reason = refusal）。由 REPL 捕获并回滚本轮历史。 */
    public static class RefusalException extends RuntimeException {
        public RefusalException(String message) {
            super(message);
        }
    }

    private static final String TRUNCATED_TOOL_USE_MESSAGE =
            "工具未执行：本次回复因达到 max_tokens 上限被截断，工具参数可能不完整。请把任务拆成更小的步骤（例如分多次写入文件）后重试。";

    private final AnthropicClient client;
    private final AgentConfig config;
    private final ToolExecutor toolExecutor;
    private final String systemPrompt;

    public AgentLoop(AnthropicClient client, AgentConfig config, ToolExecutor toolExecutor) {
        this.client = client;
        this.config = config;
        this.toolExecutor = toolExecutor;
        this.systemPrompt = PromptLoader.systemPrompt(WORKDIR);
    }

    /**
     * 运行一轮 agent 循环，直到模型不再调用工具。
     *
     * @return 最后一次模型响应（REPL 从中取文本打印）
     * @throws RefusalException 模型拒绝回答时
     * @throws com.anthropic.errors.AnthropicException API 调用失败时（由 REPL 统一处理）
     */
    public Message run(List<MessageParam> messages) {
        while (true) {
            Message response = this.sendApiRequest(messages);
            StopReason stopReason = response.stopReason().orElse(null);

            // refusal：不追加到历史、不执行任何工具，交给 REPL 回滚
            if (StopReason.REFUSAL.equals(stopReason)) {
                throw new RefusalException(extractText(response));
            }

            // 空内容的 assistant 消息会导致下一次请求 400，直接跳过
            if (!response.content().isEmpty()) {
                messages.addLast(assistantMessageFromResponse(response));
            }

            List<ToolUseBlock> toolCalls = extractToolCalls(response);
            boolean truncated = StopReason.MAX_TOKENS.equals(stopReason);

            if (toolCalls.isEmpty()) {
                if (truncated) {
                    Ansi.warn("回复因达到 token 上限被截断（stop_reason = " + stopReason + "），可以输入「继续」让模型接着写。");
                }
                return response;
            }

            List<ContentBlockParam> results = new ArrayList<>();
            for (ToolUseBlock block : toolCalls) {
                IO.println(Ansi.yellow("> " + block.name() + " : "
                        + Ansi.truncate(String.valueOf(block._input()), config.toolResultShowLimit())));

                // 被截断的 tool_use 参数可能不完整，不执行，但仍要返回 tool_result，否则历史不合法
                ToolExecutionResult result = truncated
                        ? new ToolExecutionResult(TRUNCATED_TOOL_USE_MESSAGE, false)
                        : toolExecutor.execute(block);

                String shown = Ansi.truncate(result.output(), config.toolResultShowLimit());
                IO.println(result.success() ? Ansi.gray(shown) : Ansi.red(shown));

                results.addLast(buildContentFromToolResult(block.id(), result));
            }
            messages.addLast(MessageParam.ofUserOfContentBlockParams(results));
        }
    }

    private Message sendApiRequest(List<MessageParam> messages) {
        MessageCreateParams params = MessageCreateParams.builder()
                .model(config.model())
                .maxTokens(config.maxTokens())
                .system(systemPrompt)
                .tools(toolExecutor.getTools())
                .messages(messages)
                .build();
        return this.client.messages().create(params);
    }

    private MessageParam assistantMessageFromResponse(Message response) {
        return MessageParam.ofAssistantOfContentBlockParams(
                response.content().stream()
                        .map(ContentBlock::toParam)
                        .toList()
        );
    }

    private ContentBlockParam buildContentFromToolResult(String toolUseId, ToolExecutionResult result) {
        return ContentBlockParam.ofToolResult(
                ToolResultBlockParam.builder()
                        .toolUseId(toolUseId)
                        .content(result.output())
                        .isError(!result.success())
                        .build()
        );
    }

    private List<ToolUseBlock> extractToolCalls(Message response) {
        return response.content().stream()
                .filter(ContentBlock::isToolUse)
                .map(ContentBlock::asToolUse)
                .toList();
    }

    /** 拼接响应中所有 text 块。 */
    public static String extractText(Message response) {
        StringBuilder sb = new StringBuilder();
        response.content().forEach(block -> block.text().ifPresent(t -> {
            if (!sb.isEmpty()) sb.append('\n');
            sb.append(t.text());
        }));
        return sb.toString();
    }
}
