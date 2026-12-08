package com.learn.agent.tool.impl;

import com.anthropic.core.JsonValue;
import com.anthropic.models.messages.Tool;
import com.learn.agent.config.AgentConfig;
import com.learn.agent.tool.AgentTool;
import com.learn.agent.tool.ToolExecutionResult;

import java.io.*;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import static com.learn.agent.config.AgentConfig.WORKDIR;
import static com.learn.agent.constants.DangerousConstants.DENY_LIST;
import static com.learn.agent.constants.ToolConstants.*;

@AgentTool
public class BashTool extends BaseToolHandler {

    /*
        TODO: a session level bash tool
        In a single session : sequential execution, executions are split by a specific marker
        Each session has its own bash process
        Use a pre defined stdin to execute commands
    */
    private enum porpertyEnum { command }

    private static final Charset OUTPUT_CHARSET = IS_WINDOWS
            ? Charset.forName(System.getProperty("native.encoding"), StandardCharsets.UTF_8)
            : StandardCharsets.UTF_8;

    public BashTool(){
        super(
            "bash",
            """
                Run a shell command.
                Do not use this tool when you have other tools that can finish the task
            """,
            Map.of(porpertyEnum.command.toString(), buildStringPropertyMap(null))
        );
    }

    @Override
    public Tool getToolDefinition() {
        return buildToolFromParams(List.of(porpertyEnum.command.toString()));
    }

    @Override
    public ToolExecutionResult handle(Map<String, JsonValue> input,  AgentConfig config) {
        if(!input.containsKey("command"))
            return new ToolExecutionResult(
                    String.format("%s : 缺少参数 'command' -> string", TOOL_EXECUTION_EXCEPTION),
                    false
            );

        String command = input.get("command").toString();
        if(command.isBlank()){
            return new ToolExecutionResult(
                    String.format("%s : 非法参数 'command' -> string, 不应为空", TOOL_EXECUTION_EXCEPTION),
                    false
            );
        }

        Optional<String> hit = Arrays.stream(DENY_LIST).filter(command::contains).findFirst();
        if(hit.isPresent()){
            return new ToolExecutionResult(
                    String.format("%s : 危险命令被拦截 - 包含 '%s'", TOOL_EXECUTION_EXCEPTION, hit.get()),
                    false
            );
        }

        ProcessBuilder pb = new ProcessBuilder(
                IS_WINDOWS?
                        List.of("cmd.exe","/c",command)
                        : List.of("sh","-c",command));
        pb.directory(WORKDIR.toFile());
        pb.redirectErrorStream(true);

        Process process;
        try {
            process = pb.start();
        } catch (IOException e) {
            return buildExecutionFailedResult(e);
        }

        // 关闭 stdin：等待输入的命令（如 pause、set /p、read）会立即拿到 EOF，而不是一直卡住
        try {
            process.getOutputStream().close();
        } catch (IOException _) {}

        ProcessOutputReader reader = new ProcessOutputReader(process.getInputStream(), config.bashOutputCharLimit());

        try{
            Thread readerThread = Thread.ofVirtual().start(reader);

            boolean isFinished = process.waitFor(config.bashTimeoutSeconds(), TimeUnit.SECONDS);
            if(!isFinished){
                killTreeProcesses(process);
                readerThread.join(BASHTOOL_READERTHREAD_JOIN_TIMEOUT);
                return new ToolExecutionResult(
                        String.format("%s - %s : 执行超时(%ds)，已终止进程。已有输出:\n%s",
                            TOOL_EXECUTION_EXCEPTION, this.name(), config.bashTimeoutSeconds(), reader.getOutput()),
                            false
                );
            }

            readerThread.join(BASHTOOL_READERTHREAD_JOIN_TIMEOUT);
        } catch (InterruptedException e) {
            killTreeProcesses(process);
            Thread.currentThread().interrupt();
            return new ToolExecutionResult(TOOL_EXECUTION_EXCEPTION + " - " + this.name() + " : 执行被中断", false);
        }

        String output = reader.getOutput();
        int exitCode = process.exitValue();
        if(exitCode != 0){
            // 非零退出码对模型是有用的信息，但不算工具执行失败（例如 findstr 没匹配到也返回 1
            output = output + "\n[exit code: " + exitCode + "]";
        }
        return new ToolExecutionResult(output, true);
    }

    private void killTreeProcesses(Process process){
        process.descendants().forEach(ProcessHandle::destroyForcibly);
        process.destroyForcibly();
    }

    private static final class ProcessOutputReader implements Runnable {
        private final InputStream inputStream;
        private final StringBuilder output  = new StringBuilder();
        private final int outputLimit;
        private boolean isOverFlow = false;

        private ProcessOutputReader(InputStream inputStream, int outputLimit) {
            this.inputStream = inputStream;
            this.outputLimit = outputLimit;
        }

        @Override
        public void run() {
            try(BufferedReader reader =
                        new BufferedReader(
                                new InputStreamReader(inputStream, OUTPUT_CHARSET)))
            {
                String line;
                while((line = reader.readLine()) != null){
                    synchronized (this) {
                        int room = outputLimit - output.length();
                        if(room > line.length()){
                            output.append(line);
                        }else{
                            output.append(line, 0, room);
                            isOverFlow = true;
                        }
                        output.append(System.lineSeparator());
                    }
                }
            } catch (IOException e) {
                //出现错误需要完整错误信息，不再受limit限制
                synchronized (this) {
                    output.append(System.lineSeparator())
                            .append("[注意：执行结果读取错误，输出结果被中断]")
                            .append(System.lineSeparator());
                }
            }
        }

        synchronized String getOutput(){
            String finalOutput = output.toString().strip();
            if(output.isEmpty())
                return "(No output)\n";
            if(isOverFlow)
                return finalOutput +
                        String.format(
                                "\n[注意：输出过长已被截断,共%d字符，仅保留前%d个]",
                                finalOutput.length(),outputLimit
                        );
            return finalOutput;
        }
    }



}
