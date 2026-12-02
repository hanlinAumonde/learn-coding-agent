package com.learn.agent.tool;

import com.anthropic.core.JsonValue;
import com.anthropic.models.messages.Tool;
import com.anthropic.models.messages.ToolUnion;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.learn.agent.cli.Ansi;
import com.learn.agent.config.AgentConfig;
import com.learn.agent.tool.impl.*;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static com.learn.agent.constants.ToolConstants.TOOL_DEFINITIONS;

public class ToolRegistry {

    private final Map<String, ToolHandler> toolHandlers = new ConcurrentHashMap<>();

    private List<ToolUnion> tools = List.of();

    private final ObjectMapper mapper = new ObjectMapper();
    private final AgentConfig config;

    private record ToolDefinition(
            String name,
            String description,
            @JsonProperty("input_schema") InputSchema inputSchema
    ){}

    private record InputSchema(
            String type,
            Map<String, JsonNode> properties,
            List<String> required
    ){}

    public static ToolRegistry loadToolRegistry(AgentConfig config) {
        ToolRegistry toolRegistry = new ToolRegistry(config);
        toolRegistry.loadToolDefinitions();
        return toolRegistry;
    }

    private ToolRegistry(AgentConfig config) {
        this.config = config;
    }

    private List<ToolDefinition> registerAllToolHandlers(List<ToolDefinition> toolDefinitions){
        this.register(new BashTool(config), toolDefinitions);
        this.register(new ReadFileTool(config), toolDefinitions);
        this.register(new WriteFileTool(), toolDefinitions);
        this.register(new EditFileTool(), toolDefinitions);
        this.register(new GlobTool(config), toolDefinitions);
        return this.verifyAvailableTools(toolDefinitions);
    }

    public void loadToolDefinitions() {
        List<ToolDefinition> toolDefinitions = null;
        try(InputStream is = ToolRegistry.class.getClassLoader().getResourceAsStream(TOOL_DEFINITIONS)){
            if(is == null){
                throw new IllegalArgumentException("工具定义文件不存在，没有工具被加载");
            }
            toolDefinitions = this.mapper.readValue(is, new TypeReference<>() {});
        }catch(IllegalArgumentException e) {
            Ansi.error(e.getMessage());
            return;
        }catch(Exception e){
            Ansi.error("工具定义文件解析错误，没有工具被加载：" + e.getMessage());
            return;
        }
        if(toolDefinitions.isEmpty()){
            Ansi.warn("未检测到可用工具");
            return;
        }
        this.tools = this.registerAllToolHandlers(toolDefinitions)
                .stream()
                .map(this::toAnthropicTool)
                .map(ToolUnion::ofTool)
                .toList();
    }

    private Tool toAnthropicTool(ToolDefinition toolDefinition) {
        InputSchema rawInputSchema = toolDefinition.inputSchema();

        Tool.InputSchema.Properties.Builder propertiesBuilder =
                Tool.InputSchema.Properties.builder();

        Map<String, JsonNode> properties =
                rawInputSchema.properties() == null ? Map.of() : rawInputSchema.properties();

        properties.forEach((propertyName, propertyDefinition) -> {
            propertiesBuilder.putAdditionalProperty(
                    propertyName,
                    JsonValue.fromJsonNode(propertyDefinition)
            );
        });

        Tool.InputSchema.Builder inputSchemaBuilder = Tool.InputSchema.builder()
                .properties(propertiesBuilder.build());
        // JSON 中可以不写 required，此时传 null 会 NPE
        if (rawInputSchema.required() != null) {
            inputSchemaBuilder.required(rawInputSchema.required());
        }
        Tool.InputSchema inputSchema = inputSchemaBuilder.build();

        return Tool.builder()
                .name(toolDefinition.name())
                .description(toolDefinition.description())
                .inputSchema(inputSchema)
                .build();
    }

    private void register(ToolHandler toolHandler, List<ToolDefinition> toolDefinitions){
        if(toolDefinitions.stream().
                anyMatch(toolDefinition ->
                        toolDefinition.name().equals(toolHandler.name()))) {
            this.toolHandlers.putIfAbsent(toolHandler.name(), toolHandler);
        } else {
            Ansi.warn("工具 " + toolHandler.name() + " 有实现但没有 JSON 定义，已忽略");
        }
    }

    private List<ToolDefinition> verifyAvailableTools(List<ToolDefinition> toolDefinitions){
       List<ToolDefinition> availableTools = new ArrayList<>();
       toolDefinitions.forEach((toolDefinition) -> {
           if(this.toolHandlers.containsKey(toolDefinition.name())){
              availableTools.add(toolDefinition);
           }else{
               Ansi.error("工具 " + toolDefinition.name() + " 加载失败：未能找到对应实现");
           }
       });
       return availableTools;
    }

    public List<ToolUnion> getTools() {
        return tools;
    }

    //public List<String> getToolNames() { return tools.stream().map(t -> t.asTool().name()).toList(); }

    public ToolHandler getHandler(String name) {
        return toolHandlers.get(name);
    }
}
