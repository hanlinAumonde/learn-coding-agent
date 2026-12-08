package com.learn.agent.tool;

import com.anthropic.core.JsonValue;
import com.anthropic.models.messages.ToolUnion;
import com.anthropic.models.messages.ToolUseBlock;
import com.learn.agent.config.AgentConfig;
import com.learn.agent.tool.impl.BaseToolHandler;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.learn.agent.constants.ToolConstants.TOOL_EXECUTION_EXCEPTION;

public class ToolExecutor {

    private final ToolRegistry toolRegistry;
    private final AgentConfig config;

    public ToolExecutor(ToolRegistry toolRegistry, AgentConfig config) {
        this.toolRegistry = toolRegistry;
        this.config = config;
    }

    public List<ToolUnion> getTools() { return toolRegistry.getTools(); }

    public ToolExecutionResult execute(ToolUseBlock block) {
        BaseToolHandler handler = toolRegistry.getHandler(block.name());
        if (handler == null) {
            return new ToolExecutionResult("Unknown tool: " + block.name(), false);
        }

        Optional<Map<String, JsonValue>> input = block._input().asObject();
        if (input.isEmpty()) {
            return new ToolExecutionResult(
                    TOOL_EXECUTION_EXCEPTION + " - " + block.name() + " : 工具输入不是 JSON 对象", false);
        }

        try {
            return handler.handle(input.get(), config);
        } catch (RuntimeException e) {
            return handler.buildExecutionFailedResult(e);
        }
    }
}
