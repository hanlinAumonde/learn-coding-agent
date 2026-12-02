package com.learn.agent.constants;

import java.util.List;

public class ToolConstants {
    public static String TOOL_DEFINITIONS = "tools/tool_definitions.json";

    public static boolean IS_WINDOWS = System.getProperty("os.name", "").startsWith("Windows");

    public static String TOOL_EXECUTION_EXCEPTION = "Error during executing tool";

    //内部值，不提供外部配置
    public static int BASHTOOL_READERTHREAD_JOIN_TIMEOUT = 1000;
}
