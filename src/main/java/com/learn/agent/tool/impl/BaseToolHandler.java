package com.learn.agent.tool.impl;

import com.anthropic.core.JsonValue;
import com.anthropic.models.messages.Tool;
import com.anthropic.models.messages.Tool.InputSchema;
import com.learn.agent.config.AgentConfig;
import com.learn.agent.tool.ToolExecutionResult;

import java.util.List;
import java.util.Map;

import static com.learn.agent.constants.ToolConstants.TOOL_EXECUTION_EXCEPTION;

//public interface BaseToolHandler {
public abstract class BaseToolHandler {

    private final String name;
    private final String description;
    private final Map<String,Object> properties;

    protected static final Map.Entry<String,String> STRING_PROPERTY = Map.entry("type", "string");
    protected static final Map.Entry<String,String> INTEGER_PROPERTY = Map.entry("type", "integer");

    protected static Map<String,Object> buildStringPropertyMap(String propDescription){
        if(propDescription == null || propDescription.isBlank()){
            return Map.ofEntries(STRING_PROPERTY);
        }
        return Map.ofEntries(
                STRING_PROPERTY,
                Map.entry("description", propDescription)
        );
    }

    protected static Map<String,Object> buildArrayPropertyMap(
            String propDescription,
            Map.Entry<String,String> elementType)
    {
        if(elementType == null){
            throw new IllegalArgumentException("工具的列表参数缺少元素类型定义");
        }else if(propDescription == null || propDescription.isBlank()){
            return Map.ofEntries(
                    Map.entry("type","array"), Map.entry("items", elementType));
        }
        return Map.ofEntries(
                Map.entry("type","array"),
                Map.entry("description", propDescription),
                Map.entry("items", elementType)
        );
    }

    BaseToolHandler(
            String name,
            String description,
            Map<String,Object> properties) {
        this.name = name;
        this.description = description;
        this.properties = properties;
    }

    public String name() { return name;};

    public abstract ToolExecutionResult handle(Map<String, JsonValue> input, AgentConfig config);

    public abstract Tool getToolDefinition();

    public ToolExecutionResult buildExecutionFailedResult(Exception exception){
        return new ToolExecutionResult(
                TOOL_EXECUTION_EXCEPTION + " - " + this.name() + " :\n" + exception,
                false
        );
    }

    Tool buildToolFromParams(List<String> required){
        Tool.Builder builder = new Tool.Builder();
        builder.name(name);
        builder.description(description);

        InputSchema.Builder inputSchema = InputSchema.builder();
        inputSchema.properties(JsonValue.from(properties));
        if(required != null && !required.isEmpty()){
            inputSchema.required(required);
        }

        return builder.inputSchema(inputSchema.build()).build();
    };
}
