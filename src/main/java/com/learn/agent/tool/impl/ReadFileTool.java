package com.learn.agent.tool.impl;

import com.anthropic.core.JsonValue;
import com.anthropic.models.messages.Tool;
import com.learn.agent.config.AgentConfig;
import com.learn.agent.tool.AgentTool;
import com.learn.agent.tool.PathGuard;
import com.learn.agent.tool.ToolExecutionResult;

import java.io.BufferedReader;
import java.nio.charset.MalformedInputException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static com.learn.agent.constants.ToolConstants.TOOL_EXECUTION_EXCEPTION;

@AgentTool
public class ReadFileTool extends BaseToolHandler {

    private enum propertyEnum { path, offset }

    public ReadFileTool(){
        super(
            "read_file",
            """
                Read file contents. Each time you can only read at most 512 KiB.
                If a file could be too large, you could use 'offset',
                which will be added at the end of tool use result,
                to read file by page
            """,
            Map.of(
                propertyEnum.path.toString(), STRING_PROPERTY,
                propertyEnum.offset.toString(), INTEGER_PROPERTY
            )
        );
    }

    @Override
    public Tool getToolDefinition() {
        return buildToolFromParams(List.of(propertyEnum.path.toString()));
    }

    @Override
    public ToolExecutionResult handle(Map<String, JsonValue> input, AgentConfig config) {
        if(!input.containsKey("path")){
            return new ToolExecutionResult(
                    String.format("%s : 缺失参数 : 'path' -> string", TOOL_EXECUTION_EXCEPTION),
                    false
            );
        }

        String path = input.get("path").toString();
        int offset;
        try {
            offset = parseInt(input.get("offset"));
        } catch (RuntimeException e) {
            return new ToolExecutionResult(
                    String.format("%s: 非法参数 'offset' -> integer : %s", TOOL_EXECUTION_EXCEPTION, input.get("offset")),
                    false
            );
        }

        if(offset < 0){
            return new ToolExecutionResult(
                    String.format("%s: 非法参数 'offset' -> integer, 不应为负数", TOOL_EXECUTION_EXCEPTION),
                    false
            );
        }

        Path safePath;
        try{
            safePath = PathGuard.safePathForRead(path);
        } catch (Exception e) {
            return buildExecutionFailedResult(e);
        }

        int maxBytes = config.readFileMaxBytesPerCall();
        StringBuilder output = new StringBuilder();
        long usedBytes = 0;   // 累计计数，避免每行都对整个 output 重新编码（O(n²)）
        int index = 0;
        try(BufferedReader reader = Files.newBufferedReader(safePath, StandardCharsets.UTF_8)){
            String line;
            while ((line = reader.readLine()) != null){
                if(index < offset) {
                    index++;
                    continue;
                }

                int lineBytes = utf8Length(line) + 1;
                if(usedBytes + lineBytes > maxBytes){
                    if(usedBytes == 0){
                        output.append(truncateToBytes(line, maxBytes))
                                .append("\n... (该行超过单次读取上限，已截断)\n");
                        index++;
                    }
                    buildOffsetPrompt(output, index, false);
                    return new ToolExecutionResult(output.toString(), true);
                }

                output.append(line).append("\n");
                usedBytes += lineBytes;
                index++;
            }
        } catch (MalformedInputException e) {
            return new ToolExecutionResult(
                    String.format("%s : %s 不是 UTF-8 文本文件（可能是二进制文件）", TOOL_EXECUTION_EXCEPTION, path),
                    false
            );
        } catch (Exception e) {
            return buildExecutionFailedResult(e);
        }

        if(offset > 0 && offset >= index){
            return new ToolExecutionResult(
                    String.format("%s : offset %d 超出文件总行数 %d", TOOL_EXECUTION_EXCEPTION, offset, index),
                    false
            );
        }
        if(index == 0){
            return new ToolExecutionResult("(空文件)", true);
        }
        buildOffsetPrompt(output, index, true);
        return new ToolExecutionResult(output.toString(), true);
    }

    /** 数字直接取值；模型偶尔会把整数传成字符串 "10"，也兼容。 */
    private static int parseInt(JsonValue raw){
        if (raw == null) return 0;
        if (raw.asNumber().isPresent()) {
            return ((Number) raw.asNumber().get()).intValue();
        }
        return Integer.parseInt(raw.toString().strip());
    }

    private static int utf8CharLength(int cp){
        return cp < 0x80 ? 1 : cp < 0x800 ? 2 : cp < 0x10000 ? 3 : 4;
    }

    private static int utf8Length(String s){
        int bytes = 0;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            bytes += utf8CharLength(cp);
            i += Character.charCount(cp);
        }
        return bytes;
    }

    /** 按 UTF-8 字节数截断，不会切断多字节字符。 */
    private static String truncateToBytes(String s, int maxBytes){
        int bytes = 0;
        int i = 0;
        while (i < s.length()) {
            int cp = s.codePointAt(i);
            bytes += utf8CharLength(cp);
            if (bytes > maxBytes) break;
            i += Character.charCount(cp);
        }
        return s.substring(0, i);
    }

    private void buildOffsetPrompt(StringBuilder output, int offset, boolean complete){
        String prompt = complete?
                "文件已被完整读取" :
                String.format("""
                    <file-offset>
                        当前 offset: %s
                        使用这个 offset 进行该文件的下一次读取
                    </file-offset>
                """, offset);
        output.append(prompt).append("\n");
    }
}
