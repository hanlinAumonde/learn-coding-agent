package com.learn.agent.config;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Optional;
import java.util.Properties;

/**
 * 读取 Agent 配置。
 * <p>
 * 优先级（后者覆盖前者）：
 * <ol>
 *     <li>classpath 下的 {@code agent.properties}（默认值，可提交）</li>
 *     <li>工作目录下的 {@code agent.local.properties}（私密/本机值，已被 git 忽略，可不存在）</li>
 *     <li>同名环境变量</li>
 * </ol>
 */
public final class AgentConfig {

    private static final String DEFAULT_PROP = "agent.properties";

    private static final String LOCAL_PROP = "agent.local.properties";

    public static final Path WORKDIR = Paths.get("").toAbsolutePath().normalize();

    // ---- 配置项名称 ----
    public static final String ANTHROPIC_BASE_URL = "ANTHROPIC_BASE_URL";
    public static final String ANTHROPIC_API_KEY = "ANTHROPIC_API_KEY";
    public static final String ANTHROPIC_AUTH_TOKEN = "ANTHROPIC_AUTH_TOKEN";
    public static final String MODEL_ID = "MODEL_ID";
    public static final String API_SINGLE_REQUEST_MAX_TOKENS = "API_SINGLE_REQUEST_MAX_TOKENS";
    public static final String BASH_OUTPUT_CHAR_LIMIT = "BASH_OUTPUT_CHAR_LIMIT";
    public static final String BASH_TIMEOUT_SECONDS = "BASH_TIMEOUT_SECONDS";
    public static final String READ_FILE_MAX_BYTES_PER_CALL = "READ_FILE_MAX_BYTES_PER_CALL";
    public static final String GLOB_MATCHES_LIMIT = "GLOB_MATCHES_LIMIT";
    public static final String TOOL_RESULT_SHOW_LIMIT = "TOOL_RESULT_SHOW_LIMIT";

    private final Properties props;

    private AgentConfig(Properties props) {
        this.props = props;
    }

    /** 加载配置并校验必填项。 */
    public static AgentConfig load() {
        AgentConfig config = new AgentConfig(loadProperties());
        config.validate();
        return config;
    }

    private static Properties loadProperties() {
        Properties prop = new Properties();
        loadFromClasspath(prop);
        loadFromFileIfExists(prop, WORKDIR.resolve(LOCAL_PROP));
        return prop;
    }

    private static void loadFromClasspath(Properties prop) {
        InputStream in = AgentConfig.class.getClassLoader().getResourceAsStream(AgentConfig.DEFAULT_PROP);
        if (in == null) {
            throw new IllegalStateException("classpath 中找不到默认配置文件: " + AgentConfig.DEFAULT_PROP);
        }
        // 用 Reader + UTF-8，避免 Properties.load(InputStream) 按 ISO-8859-1 解析导致中文乱码
        try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            prop.load(reader);
        } catch (IOException e) {
            throw new UncheckedIOException("读取配置失败: " + AgentConfig.DEFAULT_PROP, e);
        }
    }

    private static void loadFromFileIfExists(Properties prop, Path file) {
        if (!Files.isRegularFile(file)) {
            return; // 本地文件可选
        }
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            prop.load(reader); // 同名 key 覆盖默认值
        } catch (IOException e) {
            throw new UncheckedIOException("读取配置失败: " + file, e);
        }
    }

    /** 启动时就检查必填项，而不是等到调用 API 才失败。 */
    private void validate() {
        getRequired(MODEL_ID);
        if (apiKey().isEmpty() && authToken().isEmpty()) {
            throw new IllegalStateException(
                    "缺少凭证：请在 " + LOCAL_PROP + " 或环境变量中设置 "
                            + ANTHROPIC_API_KEY + " 或 " + ANTHROPIC_AUTH_TOKEN);
        }
        // 数值项提前解析一遍，格式错误立即暴露
        maxTokens();
        bashOutputCharLimit();
        bashTimeoutSeconds();
        readFileMaxBytesPerCall();
        globMatchesLimit();
        toolResultShowLimit();
    }

    // ---- 通用读取 ----

    /** 环境变量 > 配置文件；空白值视为未配置。 */
    public Optional<String> get(String key) {
        String env = System.getenv(key);
        if (env != null && !env.isBlank()) {
            return Optional.of(env.trim());
        }
        String value = props.getProperty(key);
        if (value != null && !value.isBlank()) {
            return Optional.of(value.trim());
        }
        return Optional.empty();
    }

    public String getRequired(String key) {
        return get(key).orElseThrow(() -> new IllegalStateException("缺少必填配置项: " + key));
    }

    public int getRequiredInt(String key) {
        String raw = getRequired(key);
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            throw new IllegalStateException("配置项 " + key + " 不是整数: " + raw, e);
        }
    }

    // ---- 具体配置项 ----

    public Optional<String> baseUrl() {
        return get(ANTHROPIC_BASE_URL);
    }

    public Optional<String> apiKey() {
        return get(ANTHROPIC_API_KEY);
    }

    public Optional<String> authToken() {
        return get(ANTHROPIC_AUTH_TOKEN);
    }

    public String model() {
        return getRequired(MODEL_ID);
    }

    public long maxTokens() {
        return getRequiredInt(API_SINGLE_REQUEST_MAX_TOKENS);
    }

    public int bashOutputCharLimit() {
        return getRequiredInt(BASH_OUTPUT_CHAR_LIMIT);
    }

    public int bashTimeoutSeconds() {
        return getRequiredInt(BASH_TIMEOUT_SECONDS);
    }

    public int readFileMaxBytesPerCall() {
        // config 中保存的是KiB， 需要转换为字节数
        return 1024 * getRequiredInt(READ_FILE_MAX_BYTES_PER_CALL);
    }

    public int globMatchesLimit() {
        return getRequiredInt(GLOB_MATCHES_LIMIT);
    }

    public int toolResultShowLimit() {
        return getRequiredInt(TOOL_RESULT_SHOW_LIMIT);
    }
}
