package com.learn.agent.cli;

/**
 * 终端 ANSI 颜色小工具。
 * <p>
 * 约定：提示符青色、工具调用黄色、工具输出灰色、警告黄色、错误红色。
 */
public final class Ansi {

    public static final String RESET = "\033[0m";
    private static final String BOLD = "\033[1m";
    private static final String RED = "\033[31m";
    private static final String GREEN = "\033[32m";
    private static final String YELLOW = "\033[33m";
    private static final String CYAN = "\033[36m";
    private static final String GRAY = "\033[90m";

    private Ansi() {
    }

    public static String bold(String s)   { return BOLD + s + RESET; }
    public static String red(String s)    { return RED + s + RESET; }
    public static String green(String s)  { return GREEN + s + RESET; }
    public static String yellow(String s) { return YELLOW + s + RESET; }
    public static String cyan(String s)   { return CYAN + s + RESET; }
    public static String gray(String s)   { return GRAY + s + RESET; }

    public static void warn(String s)  { IO.println(yellow("[警告] " + s)); }
    public static void error(String s) { IO.println(red("[错误] " + s)); }

    /** 超过 limit 个字符时截断，并注明被省略的字符数。 */
    public static String truncate(String s, int limit) {
        if (s.length() <= limit) return s;
        return s.substring(0, limit) + String.format("\n... (+%d chars)", s.length() - limit);
    }
}
