package com.learn.agent.tool.impl;

import com.anthropic.core.JsonValue;
import com.anthropic.models.messages.Tool;
import com.fasterxml.jackson.core.type.TypeReference;
import com.learn.agent.config.AgentConfig;
import com.learn.agent.tool.AgentTool;
import com.learn.agent.tool.PathGuard;
import com.learn.agent.tool.ToolExecutionResult;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;

import static com.learn.agent.config.AgentConfig.WORKDIR;
import static com.learn.agent.constants.ToolConstants.TOOL_EXECUTION_EXCEPTION;

@AgentTool
public class GlobTool extends BaseToolHandler {

    private enum propertyEnum { pattern, ignore }

    public GlobTool() {
        super(
            "glob",
            """
                Find files matching a glob pattern; ** matches recursively.
                You can use 'ignore' to ignore some files or directories
            """,
            Map.of(
                propertyEnum.pattern.toString(), buildStringPropertyMap("""
                    Find files matching a glob pattern; ** matches recursively.
                    You can use 'ignore' to ignore some files or directories
                """),
                propertyEnum.ignore.toString(), buildArrayPropertyMap(null, STRING_PROPERTY)
            )
        );
    }

    @Override
    public Tool getToolDefinition() {
        return buildToolFromParams(List.of(propertyEnum.pattern.toString()));
    }

    @Override
    public ToolExecutionResult handle(Map<String, JsonValue> input, AgentConfig config) {
        if(!input.containsKey("pattern")){
            return new ToolExecutionResult(
                    String.format("%s : 缺失参数 : 'pattern' -> string", TOOL_EXECUTION_EXCEPTION),
                    false
            );
        }

        String pattern = input.get("pattern").toString().replace('\\', '/');
        if(pattern.isBlank()){
            return new ToolExecutionResult(
                    String.format("%s : 非法参数 'pattern' -> string, 不应为空", TOOL_EXECUTION_EXCEPTION),
                    false
            );
        }
        List<String> ignoreCases = List.of();
        if(input.containsKey("ignore")){
            try {
                ignoreCases = input.get("ignore").convert(new TypeReference<>() {});
            } catch (RuntimeException e) {
                return new ToolExecutionResult(
                        String.format("%s : 非法参数 'ignore' -> string[] : %s", TOOL_EXECUTION_EXCEPTION, input.get("ignore")),
                        false
                );
            }
        }

        List<PathMatcher> matchers;
        try {
            matchers = buildMatchers(pattern);
        } catch (IllegalArgumentException e) {
            return new ToolExecutionResult(
                    String.format("%s : 非法的 glob 模式 '%s' : %s", TOOL_EXECUTION_EXCEPTION, pattern, e.getMessage()),
                    false
            );
        }

        Set<String> matchedPaths = new TreeSet<>();
        try{
            Files.walkFileTree(WORKDIR, createFileVisitor(matchers, ignoreCases, matchedPaths));
        } catch (Exception e) {
            return buildExecutionFailedResult(e);
        }

        if(matchedPaths.isEmpty()){
            return new ToolExecutionResult("(no matches)", true);
        }
        int limit = config.globMatchesLimit();
        String result = String.join("\n", matchedPaths.stream().limit(limit).toList());
        if(matchedPaths.size() > limit){
            result += String.format("\n... (共匹配 %d 个，仅显示前 %d 个，请缩小匹配范围)", matchedPaths.size(), limit);
        }
        return new ToolExecutionResult(result, true);
    }

    /**
     * Java 的 {@code **}/ 至少匹配一层目录，所以 {@code **}/*.java 匹配不到根目录下的文件；
     */
    private static List<PathMatcher> buildMatchers(String pattern) {
        FileSystem fs = FileSystems.getDefault();
        List<PathMatcher> matchers = new ArrayList<>();
        matchers.add(fs.getPathMatcher("glob:" + pattern));
        String p = pattern;
        while (p.startsWith("**/")) {
            p = p.substring("**/".length());
            matchers.add(fs.getPathMatcher("glob:" + p));
        }
        return matchers;
    }

    private FileVisitor<Path> createFileVisitor(
            List<PathMatcher> matchers,
            List<String> ignoreCases,
            Set<String> matchedPaths
    ) {
        return new SimpleFileVisitor<>(){
            @NotNull
            @Override
            public FileVisitResult preVisitDirectory(@NotNull Path dir, @NotNull BasicFileAttributes attrs) {
                if(!dir.equals(WORKDIR) && ignoreCases.contains(dir.getFileName().toString())){
                    return FileVisitResult.SKIP_SUBTREE;
                }
                return FileVisitResult.CONTINUE;
            }

            @NotNull
            @Override
            public FileVisitResult visitFile(@NotNull Path file, @NotNull BasicFileAttributes attrs) {
                if(ignoreCases.contains(file.getFileName().toString())){
                    return FileVisitResult.CONTINUE;
                }
                // 默认不跟随软链接，只有软链接本身需要检查是否指向工作目录外
                if(attrs.isSymbolicLink()){
                    try{
                        PathGuard.safePathForRead(file.toString());
                    } catch (Exception e) {
                        return FileVisitResult.CONTINUE; // 跳过不安全的路径
                    }
                }
                Path relative = WORKDIR.relativize(file);
                if(matchers.stream().anyMatch(m -> m.matches(relative))){
                    matchedPaths.add(relative.toString().replace('\\', '/'));
                }
                return FileVisitResult.CONTINUE;
            }

            @NotNull
            @Override
            public FileVisitResult visitFileFailed(@NotNull Path file, @NotNull IOException exc) {
                // 无权限访问的文件/目录直接跳过，默认实现会抛异常导致整个 glob 失败
                return FileVisitResult.CONTINUE;
            }
        };
    }
}
