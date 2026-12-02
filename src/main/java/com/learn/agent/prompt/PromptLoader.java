package com.learn.agent.prompt;

import org.stringtemplate.v4.ST;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import static com.learn.agent.constants.PromptConstants.*;
import static com.learn.agent.constants.ToolConstants.IS_WINDOWS;

/**
 * 从 classpath 读取 ST4 模板并渲染 system prompt（对应 code.py 48–58 行）。
 * <p>
 * 模板使用 {@code {}} 作为分隔符（ST4 默认是 {@code <>}），因此构造 {@link ST} 时显式指定。
 */
public final class PromptLoader {

    private PromptLoader() {
    }

    /** 渲染最终的 system prompt。 */
    public static String systemPrompt(Path workDir) {
        ST st = new ST(readResource(SYSTEM_TEMPLATE), DELIM_START, DELIM_STOP);
        st.add("WORKDIR", workDir.toString());
        st.add("ENVIRONMENT_PROMPT", environmentPrompt());
        return st.render();
    }

    /** 根据操作系统选择 environment 片段。 */
    static String environmentPrompt() {
        return readResource(IS_WINDOWS ? WINDOWS_ENV : UNIX_ENV);
    }

    /** 以 UTF-8 读取 classpath 资源，并去掉首尾空白（避免文件末尾换行混进 prompt）。 */
    private static String readResource(String name) {
        try (InputStream in = PromptLoader.class.getClassLoader().getResourceAsStream(name)) {
            if (in == null) {
                throw new IllegalStateException("classpath 中找不到模板: " + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).strip();
        } catch (IOException e) {
            throw new UncheckedIOException("读取模板失败: " + name, e);
        }
    }
}
