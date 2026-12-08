package com.learn.agent.tool.impl;

import com.anthropic.core.JsonValue;
import com.anthropic.models.messages.Tool;
import com.learn.agent.config.AgentConfig;
import com.learn.agent.tool.AgentTool;
import com.learn.agent.tool.PathGuard;
import com.learn.agent.tool.ToolExecutionResult;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static com.learn.agent.constants.ToolConstants.TOOL_EXECUTION_EXCEPTION;

@AgentTool
public class WriteFileTool extends BaseToolHandler {

    /*
    * TODO: check whether an existing file has already been read before this write operation
    * write_file tool need to access the current session history to check this
    * In this case, agentLoop should be an accessible process level singleton
    */
    private enum propertyEnum { path, content }

    public WriteFileTool(){
        super(
            "write_file",
            """
                Write content to a file.
                It will create a new file if it doesn't exist, otherwise it will overwrite the whole file.
                Use edit_file tool in priority when just changing part of the file
            """,
            Map.of(
                    propertyEnum.path.toString(), STRING_PROPERTY,
                    propertyEnum.content.toString(), STRING_PROPERTY
            )
        );
    }

    @Override
    public ToolExecutionResult handle(Map<String, JsonValue> input, AgentConfig config) {
        if(!input.containsKey("path") || !input.containsKey("content")){
            return new ToolExecutionResult(
                    String.format(
                            "%s : 缺失至少一个参数 - \n 'path' -> string\n 'content' -> string",
                            TOOL_EXECUTION_EXCEPTION
                    ),
                    false
            );
        }

        String path = input.get("path").toString();
        Path safePath;
        try{
            safePath = PathGuard.safePathForWrite(path);
        } catch (Exception e) {
            return buildExecutionFailedResult(e);
        }

        String content = input.get("content").toString();

        try{
            Path parent = safePath.getParent();
            if(parent != null){
                Files.createDirectories(parent);
            }
            Files.writeString(safePath, content, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return buildExecutionFailedResult(e);
        }

        return new ToolExecutionResult(
                String.format(
                        "Wrote %d bytes to %s",
                        content.getBytes(StandardCharsets.UTF_8).length,
                        safePath
                ),
                true
        );
    }

    @Override
    public Tool getToolDefinition() {
        return buildToolFromParams(
                List.of(
                        propertyEnum.path.toString(),
                        propertyEnum.content.toString()
                )
        );
    }
}
