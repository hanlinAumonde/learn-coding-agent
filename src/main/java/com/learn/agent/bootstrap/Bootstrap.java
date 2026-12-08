package com.learn.agent.bootstrap;

import com.anthropic.client.AnthropicClient;
import com.learn.agent.cli.Ansi;
import com.learn.agent.cli.REPL;
import com.learn.agent.config.AgentConfig;
import com.learn.agent.llm.ClientFactory;
import com.learn.agent.tool.ToolExecutor;
import com.learn.agent.tool.ToolRegistry;

public class Bootstrap {
    private static REPL setup(){
        AgentConfig config = AgentConfig.load();
        AnthropicClient client = ClientFactory.create(config);
        ToolRegistry toolRegistry = ToolRegistry.loadToolRegistry();
        ToolExecutor toolExecutor = new ToolExecutor(toolRegistry, config);

        return new REPL(client,config,toolExecutor);
    }

    public static REPL bootstrap(){
        REPL conversation;
        try {
            conversation = setup();
        } catch (RuntimeException e) {
            Ansi.error("启动失败：" + e.getMessage());
            System.exit(1);
            return null;
        }

        return conversation;
    }
}
