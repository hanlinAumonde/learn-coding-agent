package com.learn.agent.constants;

import java.util.List;

public class ToolConstants {
    public static String TOOL_DEFINITIONS = "tools/tool_definitions.json";

    public static String TOOL_BASE_PACKAGE = "com.learn.agent";

    public static boolean IS_WINDOWS = System.getProperty("os.name", "").startsWith("Windows");

    public static String TOOL_EXECUTION_EXCEPTION = "Error during executing tool";

    public static String TOOL_CREATION_EXCEPTION = "Error during creating tool";

    //内部值，不提供外部配置
    public static int BASHTOOL_READERTHREAD_JOIN_TIMEOUT = 1000;
}
