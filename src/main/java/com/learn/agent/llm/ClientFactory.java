package com.learn.agent.llm;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.learn.agent.config.AgentConfig;

/**
 * 根据 {@link AgentConfig} 构造 {@link AnthropicClient}。
 * <p>
 * 不使用 {@code fromEnv()}：配置统一来自 AgentConfig（properties + 环境变量），
 * 只有配置了值的项才会设置到 builder 上。
 */
public final class ClientFactory {

    private ClientFactory() {
    }

    public static AnthropicClient create(AgentConfig config) {
        AnthropicOkHttpClient.Builder builder = AnthropicOkHttpClient.builder();
        config.baseUrl().ifPresent(builder::baseUrl);
        config.apiKey().ifPresent(builder::apiKey);        // 请求头 x-api-key
        config.authToken().ifPresent(builder::authToken);  // 请求头 Authorization: Bearer
        return builder.build();
    }
}
