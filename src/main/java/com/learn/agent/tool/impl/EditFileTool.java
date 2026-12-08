package com.learn.agent.tool.impl;

import com.anthropic.core.JsonValue;
import com.anthropic.models.messages.Tool;
import com.learn.agent.config.AgentConfig;
import com.learn.agent.tool.AgentTool;
import com.learn.agent.tool.PathGuard;
import com.learn.agent.tool.ToolExecutionResult;

import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;

import static com.learn.agent.constants.ToolConstants.TOOL_EXECUTION_EXCEPTION;

@AgentTool
public class EditFileTool extends BaseToolHandler {

    private enum propertyEnum {path, old_text, new_text}

    public EditFileTool() {
        super(
            "edit_file",
            """
                Replace exact text in a file once.
                Use this tool instead of write_file when just editing some parts of the file
            """,
            Map.of(
                propertyEnum.path.toString(), buildStringPropertyMap(null),
                propertyEnum.old_text.toString(), buildStringPropertyMap(null),
                propertyEnum.new_text.toString(), buildStringPropertyMap(null)
            )
        );
    }

    @Override
    public Tool getToolDefinition() {
        return buildToolFromParams(
                List.of(
                        propertyEnum.path.toString(),
                        propertyEnum.old_text.toString(),
                        propertyEnum.new_text.toString()
                )
        );
    }

    @Override
    public ToolExecutionResult handle(Map<String, JsonValue> input,  AgentConfig config) {
        if (!(input.containsKey("path")
                && input.containsKey("old_text")
                && input.containsKey("new_text"))) {
            return new ToolExecutionResult(
                    String.format(
                            """
                                        %s : 缺失参数 :
                                        'path' -> string
                                        'old_text' -> string
                                        'new_text' -> string
                                    """,
                            TOOL_EXECUTION_EXCEPTION),
                    false
            );
        }

        String path = input.get("path").toString();
        String oldText = input.get("old_text").toString();
        String newText = input.get("new_text").toString();
        if (oldText.isEmpty()) {
            return new ToolExecutionResult(
                    String.format("%s : 非法参数 'old_text' -> string, 不应为空", TOOL_EXECUTION_EXCEPTION),
                    false
            );
        }

        Path safePath;
        Path tmpFile = null;
        try {
            safePath = PathGuard.safePathForWrite(path);
            if (!Files.isRegularFile(safePath)) {
                return new ToolExecutionResult(
                        String.format("%s: 文件不存在 - %s", TOOL_EXECUTION_EXCEPTION, path),
                        false
                );
            }

            String allText = Files.readString(safePath, StandardCharsets.UTF_8);
            int index = allText.indexOf(oldText);
            if (index < 0) {
                return new ToolExecutionResult(
                        String.format("%s : 在 %s 中未找到要修改的目标文本", TOOL_EXECUTION_EXCEPTION, path),
                        false
                );
            }
            String remainingText = allText.substring(index + oldText.length());
            if (remainingText.contains(oldText)) {
                return new ToolExecutionResult(
                        String.format("%s: old_text匹配到多处文本，请提供更精确的old_text以便于进行精确编辑", TOOL_EXECUTION_EXCEPTION),
                        false
                );
            }

            // 只替换第一次出现：String.replace 会替换全部，replaceFirst 是正则，都不合适
            String edited = allText.substring(0, index) + newText + remainingText;

            tmpFile = Files.createTempFile(safePath.getParent(), "replace-", ".tmp");
            Files.writeString(tmpFile, edited, StandardCharsets.UTF_8);
            try {
                Files.move(tmpFile, safePath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException _) {
                Files.move(tmpFile, safePath, StandardCopyOption.REPLACE_EXISTING);
            }
            tmpFile = null;
        } catch (Exception e) {
            return buildExecutionFailedResult(e);
        } finally {
            // 写入或移动失败时清理临时文件，避免在工作目录残留 replace-*.tmp
            if (tmpFile != null) {
                try {
                    Files.deleteIfExists(tmpFile);
                } catch (Exception _) {
                }
            }
        }

        return new ToolExecutionResult(
                String.format("Edited file - %s", path),
                true
        );
    }
}


