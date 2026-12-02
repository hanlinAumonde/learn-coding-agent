package com.learn.agent.tool;

import com.anthropic.core.JsonValue;
import com.anthropic.models.messages.ToolUnion;
import com.anthropic.models.messages.ToolUseBlock;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.learn.agent.constants.ToolConstants.TOOL_EXECUTION_EXCEPTION;

public class ToolExecutor {

    private final ToolRegistry toolRegistry;

    public ToolExecutor(ToolRegistry toolRegistry) {
        this.toolRegistry = toolRegistry;
    }

    public List<ToolUnion> getTools() { return toolRegistry.getTools(); }

    //public List<String> getToolNames() { return toolRegistry.getToolNames(); }

    public ToolExecutionResult execute(ToolUseBlock block) {
        ToolHandler handler = toolRegistry.getHandler(block.name());
        if (handler == null) {
            return new ToolExecutionResult("Unknown tool: " + block.name(), false);
        }

        Optional<Map<String, JsonValue>> input = block._input().asObject();
        if (input.isEmpty()) {
            return new ToolExecutionResult(
                    TOOL_EXECUTION_EXCEPTION + " - " + block.name() + " : 工具输入不是 JSON 对象", false);
        }

        try {
            return handler.handle(input.get());
        } catch (RuntimeException e) {
            return handler.buildExecutionFailedResult(e);
        }
    }
}
