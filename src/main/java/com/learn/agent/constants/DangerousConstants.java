package com.learn.agent.constants;

public final class DangerousConstants {
    /** 子串匹配：命令中包含任意一项即拦截（与 code.py 一致）。 */
    public static final String[] DENY_LIST = {"rm -rf /", "sudo", "shutdown", "reboot", "mkfs", "dd if=", "> /dev/"};
}
