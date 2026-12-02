package com.learn.agent.tool.impl;

import com.anthropic.core.JsonValue;
import com.learn.agent.config.AgentConfig;
import com.learn.agent.tool.PathGuard;
import com.learn.agent.tool.ToolExecutionResult;
import com.learn.agent.tool.ToolHandler;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Map;

import static com.learn.agent.constants.ToolConstants.TOOL_EXECUTION_EXCEPTION;

public class WriteFileTool implements ToolHandler {

    /*
    * TODO: check whether an existing file has already been read before this write operation
    * write_file tool need to access the current session history to check this
    * In this case, agentLoop should be an accessible process level singleton
    */

    public WriteFileTool(){}

    @Override
    public String name() {
        return "write_file";
    }

    @Override
    public ToolExecutionResult handle(Map<String, JsonValue> input) {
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
}
