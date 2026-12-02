package com.learn.agent.tool;

import com.anthropic.core.JsonValue;

import java.util.Map;

import static com.learn.agent.constants.ToolConstants.TOOL_EXECUTION_EXCEPTION;

public interface ToolHandler {
    String name();
    ToolExecutionResult handle(Map<String, JsonValue> input);
    default ToolExecutionResult buildExecutionFailedResult(Exception exception){
        return new ToolExecutionResult(
                TOOL_EXECUTION_EXCEPTION + " - " + this.name() + " :\n" + exception,
                false
        );
    }
}
