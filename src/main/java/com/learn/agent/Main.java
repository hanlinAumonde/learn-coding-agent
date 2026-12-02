package com.learn.agent;

import com.anthropic.client.AnthropicClient;
import com.learn.agent.cli.Ansi;
import com.learn.agent.cli.REPL;
import com.learn.agent.config.AgentConfig;
import com.learn.agent.llm.ClientFactory;
import com.learn.agent.tool.ToolExecutor;
import com.learn.agent.tool.ToolRegistry;


public class Main {
    static void main() {
        REPL conversation;
        try {
            conversation = bootstrap();
        } catch (RuntimeException e) {
            Ansi.error("启动失败：" + e.getMessage());
            System.exit(1);
            return;
        }
        conversation.start();
    }

    private static REPL bootstrap(){
        AgentConfig config = AgentConfig.load();
        AnthropicClient client = ClientFactory.create(config);
        ToolRegistry toolRegistry = ToolRegistry.loadToolRegistry(config);
        ToolExecutor toolExecutor = new ToolExecutor(toolRegistry);
        return new REPL(client,config,toolExecutor);
    }
}
