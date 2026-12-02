package com.learn.agent.cli;

import com.anthropic.client.AnthropicClient;
import com.anthropic.errors.*;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageParam;
import com.learn.agent.agent.AgentLoop;
import com.learn.agent.config.AgentConfig;
import com.learn.agent.tool.ToolExecutor;

import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Scanner;
import java.util.Set;

import static com.learn.agent.config.AgentConfig.WORKDIR;

public class REPL {
    private static final Set<String> EXIT_COMMANDS = Set.of("q", "quit", "exit");
    private static final String PROMPT = Ansi.cyan(">> ");

    private final List<MessageParam> history = new ArrayList<>();

    private final AgentLoop agentLoop;
    private final AgentConfig config;

    public REPL(AnthropicClient client, AgentConfig config, ToolExecutor toolExecutor) {
        this.agentLoop = new AgentLoop(client, config, toolExecutor);
        this.config = config;
    }

    public void start() {
        printBanner();
        // Ctrl+C 会直接终止 JVM：用钩子把终端颜色复位，避免停留在彩色状态
        Runtime.getRuntime().addShutdownHook(new Thread(() -> IO.print(Ansi.RESET + "\nBye.\n")));

        Scanner input = new Scanner(System.in, Charset.defaultCharset());
        while (true) {
            IO.print(PROMPT);
            String query;
            try {
                query = input.nextLine().strip();
            } catch (NoSuchElementException | IllegalStateException e) {
                break; // EOF：Ctrl+D (Unix) / Ctrl+Z 回车 (Windows)
            }
            if (query.isEmpty()) continue;
            if (EXIT_COMMANDS.contains(query.toLowerCase())) break;

            runTurn(query);
            IO.println();
        }
    }

    private void runTurn(String query) {
        int sizeBeforeTurn = history.size();
        history.addLast(MessageParam.ofUser(query));
        try {
            Message response = agentLoop.run(history);
            String text = AgentLoop.extractText(response);
            if (!text.isBlank()) IO.println(text);
        } catch (AgentLoop.RefusalException e) {
            Ansi.warn("模型拒绝了这个请求" + (e.getMessage().isBlank() ? "。" : "：" + e.getMessage()));
            repairHistory(sizeBeforeTurn);
        } catch (Exception e) {
            Ansi.error(describe(e));
            repairHistory(sizeBeforeTurn);
        }
    }

    /**
     * 本轮失败后修复历史。失败只会发生在请求模型时，此时历史一定以 user 消息结尾：
     * <ul>
     *     <li>只有本轮的提问（第一次请求就失败）→ 删除它，相当于这轮没发生过；</li>
     *     <li>已经执行过工具 → 保留，模型下轮能看到已做的操作
     *     （API 会把连续的 user 消息合并为一条）。</li>
     * </ul>
     */
    private void repairHistory(int sizeBeforeTurn) {
        if (history.size() == sizeBeforeTurn + 1) {
            history.removeLast();
        } else if (history.size() > sizeBeforeTurn + 1) {
            Ansi.warn("本轮已执行的工具结果仍保留在上下文中，可以输入「继续」让模型接着完成。");
        }
    }

    /** 把异常翻译成友好信息。switch 模式匹配要求从具体到宽泛排列。 */
    private String describe(Exception e) {
        return switch (e) {
            case UnauthorizedException _ ->
                    "认证失败 (401)：请检查 agent.local.properties 中的 ANTHROPIC_API_KEY / ANTHROPIC_AUTH_TOKEN";
            case PermissionDeniedException ex ->
                    "没有权限 (403)：" + apiMessage(ex);
            case NotFoundException ex ->
                    "资源不存在 (404)：请检查 MODEL_ID（当前 " + config.model() + "）和 ANTHROPIC_BASE_URL。" + apiMessage(ex);
            case RateLimitException _ ->
                    "请求过于频繁 (429)：已自动重试仍失败，请稍后再试";
            case BadRequestException ex ->
                    "请求无效 (400)：" + apiMessage(ex);
            case InternalServerException ex ->
                    "服务端错误 (" + ex.statusCode() + ")：服务暂时不可用，请稍后再试。" + apiMessage(ex);
            case AnthropicServiceException ex ->
                    "API 返回错误 (" + ex.statusCode() + ")：" + apiMessage(ex);
            case AnthropicIoException ex ->
                    "网络错误：无法连接到 API，请检查网络或 ANTHROPIC_BASE_URL（" + ex.getMessage() + "）";
            case AnthropicException ex ->
                    "SDK 错误：" + ex.getMessage();
            default ->
                    "内部错误：" + e;
        };
    }

    private static String apiMessage(AnthropicServiceException ex) {
        return ex.apiMessage().orElse(ex.getMessage());
    }

    private void printBanner() {
        IO.println(Ansi.bold("learn-coding-agent") + " - Java 版 AI Agent Demo");
        IO.println(Ansi.gray("模型: " + config.model()));
        IO.println(Ansi.gray("工作目录: " + WORKDIR));
        IO.println("输入问题后回车发送，输入 q / exit 或 Ctrl+D(Windows: Ctrl+Z 回车) 退出。\n");
    }
}
