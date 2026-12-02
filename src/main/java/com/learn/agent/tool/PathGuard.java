package com.learn.agent.tool;

import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;

import static com.learn.agent.config.AgentConfig.WORKDIR;

public class PathGuard {

    public static Path safePathForRead(String p) throws Exception {
        Path target = verifyLogicPath(p);

        // 读取要求文件必须存在，直接取真实路径做物理校验
        Path real = verifyRealPath(target);
        if (!Files.isReadable(real)) {
            throw new AccessDeniedException(real.toString(), null, "不可读取");
        }
        return real;
    }

    public static Path safePathForWrite(String p) throws Exception {
        Path target = verifyLogicPath(p);

        // 逐段物理校验：找出"最深的已存在祖先"，并确保它没逃逸
        Path current = WORKDIR;
        Path relative = WORKDIR.relativize(target);
        for (Path segment : relative) {
            Path next = current.resolve(segment);
            // 用 NOFOLLOW_LINKS 判断该段本身是否存在（区分断链）
            if (Files.exists(next, LinkOption.NOFOLLOW_LINKS)) {
                current = verifyRealPath(next);
            } else {
                break;
            }
        }

        // 最终目标若已存在，还需额外检查：不能是目录, 有写入权限
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
            Path real = verifyRealPath(target);
            if (Files.isDirectory(real)) {
                throw new IOException("目标路径是一个文件夹 - " + real);
            }
            if (!Files.isWritable(real)) {
                throw new AccessDeniedException(current.toString(), null, "不可写入");
            }
            return real;
        }

        return target;
    }

    private static Path verifyRealPath(Path target) throws Exception{
        Path real = target.toRealPath();
        if (!real.startsWith(WORKDIR)) {
            throw new SecurityException("目标为软链接，已逃逸出工作目录 - " + target);
        }
        return real;
    }

    private static Path verifyLogicPath(String p) {
        Path logic = WORKDIR.resolve(p).normalize();
        if(!logic.startsWith(WORKDIR)){
            throw new SecurityException("路径已脱离工作目录 - " + p);
        }
        return logic;
    }
}
