package com.learn.agent.tool;

import com.anthropic.models.messages.ToolUnion;
import com.learn.agent.cli.Ansi;
import com.learn.agent.tool.impl.*;
import com.sun.jdi.InvocationException;
import org.reflections.Reflections;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static com.learn.agent.constants.ToolConstants.*;

public class ToolRegistry {

    private final Map<String, BaseToolHandler> toolHandlers = new ConcurrentHashMap<>();

    private List<ToolUnion> tools = List.of();

    private ToolRegistry() {}

    public static ToolRegistry loadToolRegistry() {
        ToolRegistry toolRegistry = new ToolRegistry();
        toolRegistry.loadTools();
        return toolRegistry;
    }

    private void loadTools(){
        Reflections reflections = new Reflections(TOOL_BASE_PACKAGE);
        Class<? extends BaseToolHandler> handlerClass = BaseToolHandler.class;

        Set<Class<?>> annotatedClasses = reflections.getTypesAnnotatedWith(AgentTool.class);

        List<BaseToolHandler> baseToolHandlers = new ArrayList<>();
        for (Class<?> clazz : annotatedClasses) {
            if(clazz.isInterface() || Modifier.isAbstract(clazz.getModifiers())){
                Ansi.warn(String.format("%s: %s 为接口或抽象类",TOOL_CREATION_EXCEPTION,clazz.getName()));
                continue;
            }
            if(!handlerClass.isAssignableFrom(clazz)){
                Ansi.warn(String.format("%s: %s 无具体实现，此工具被排除", TOOL_CREATION_EXCEPTION,clazz.getName()));
            }

            try{
                Object instance = clazz.getDeclaredConstructor().newInstance();
                baseToolHandlers.add((BaseToolHandler) instance);
            } catch (NoSuchMethodException e) {
                Ansi.error(String.format("%s: %s 工具类缺少无参构造器", TOOL_CREATION_EXCEPTION,clazz.getSimpleName()));
            } catch (InvocationTargetException e){
                Throwable realException = e.getTargetException();
                Ansi.error(String.format(
                        "%s: %s 实例化失败，失败原因： \n%s",
                        TOOL_CREATION_EXCEPTION, clazz.getSimpleName(), realException.getMessage()));
            } catch (Exception e){
                Ansi.error(String.format(
                        "%s: %s 工具载入失败， 原因: \n%s",
                        TOOL_CREATION_EXCEPTION, clazz.getSimpleName(), e.getMessage()));
            }
        }

        if(baseToolHandlers.isEmpty()){
            Ansi.warn("[提示：当前无可用工具]");
            return;
        }

        List<ToolUnion> tools = new ArrayList<>();
        baseToolHandlers.forEach(toolHandler -> {
            this.toolHandlers.putIfAbsent(toolHandler.name(), toolHandler);
            tools.add(ToolUnion.ofTool(toolHandler.getToolDefinition()));
        });

        this.tools = tools;
    }

    public List<ToolUnion> getTools() {
        return tools;
    }

    public BaseToolHandler getHandler(String name) {
        return toolHandlers.get(name);
    }
}
