package com.agent.tongagent.core.tool;

import cn.hutool.json.JSONUtil;
import com.agent.tongagent.core.annotation.AgentTool;
import com.agent.tongagent.core.annotation.ToolParam;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeansException;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.*;

@Component
@Slf4j
public class ToolScanner implements ApplicationContextAware, ApplicationRunner {
    private ApplicationContext context;
    /*
     * 拿取工具的信息
     * @param
     * @return
     * */
    @Getter
    private final Map<String, List<Map<String, Object>>> toolsByBiz = new HashMap<>();

    //    拿到spring容器，并赋值
    @Override
    public void setApplicationContext(ApplicationContext applicationContext) throws BeansException {
        this.context = applicationContext;
    }

    // 这个方法会在 Bean 初始化完成后，被 Spring 自动调用一次
//    拿取容器里面的
    public void scan() {
//        拿取容器里面所有名字
        String[] beanDefinitionNames = context.getBeanDefinitionNames();
        for (String beanDefinitionName : beanDefinitionNames) {
            //        遍历每个名字，获取他们的bean实例对象
            if (beanDefinitionName.equals("toolScanner")) {
                continue;
            }
            Object bean = context.getBean(beanDefinitionName);
//            拿取对象的方法
            Method[] methods = bean.getClass().getDeclaredMethods();
            for (Method method : methods) {
//                找到方法中带有AgentTool的方法
                if (method.isAnnotationPresent(AgentTool.class)) {
                    Method tagetMethod=method;
                    AgentTool annotation = method.getAnnotation(AgentTool.class);
                    log.info("方法名称,{}",method.getName());
                   log.info("工具名称，{}",annotation.toolName());
                   log.info("备注，{}",annotation.description());
                    log.info("归属业务 {}",annotation.biz());
                    Map<String, Object> schema = buildSchema(tagetMethod);
                    toolsByBiz.computeIfAbsent(annotation.biz(), k -> new ArrayList<>()).add(schema);
                }
            }
        }
    }
    /** 取某业务可用的工具（通用 default + 该业务专属），保证不返回 null */
    public List<Map<String, Object>> getToolDefinitions(String biz) {
        List<Map<String, Object>> result = new ArrayList<>();
        result.addAll(toolsByBiz.getOrDefault("default", Collections.emptyList()));
        result.addAll(toolsByBiz.getOrDefault(biz, Collections.emptyList()));
        return result;
    }
    /*
        * 拼 Schema
        * @param 
        * @return
        * */
    private Map<String,Object> buildSchema(Method method) {
//        拿到AgentTool注解对象
        AgentTool anno = method.getAnnotation(AgentTool.class);
//        用来表明每个参数的类型
        Map<String,Object> properties = new LinkedHashMap<>();
//        必须要传值的形参
        List<String> required = new ArrayList<>();
//      拿取每个方法的形参
        for (Parameter p : method.getParameters()) {
//            拿到注解为ToolParam的形参
            ToolParam tp = p.getAnnotation(ToolParam.class);
            if (tp == null) continue;
//用来封装形参的类型和备注
            Map<String,Object> def = new LinkedHashMap<>();
            def.put("type", javaTypeToJsonType(p.getType()));
            def.put("description", tp.value());
//封装形参字符串
            properties.put(tp.name(), def);
            if (tp.required()) {
                required.add(tp.name());
            }
        }

        // 往下三层拼装
        Map<String,Object> parameters = new LinkedHashMap<>();
        parameters.put("type", "object");
        parameters.put("properties", properties);
        parameters.put("required", required);

        Map<String,Object> function = new LinkedHashMap<>();
        function.put("name", anno.toolName());
        function.put("description", anno.description());
        function.put("parameters", parameters);

        Map<String,Object> tool = new LinkedHashMap<>();
        tool.put("type", "function");
        tool.put("function", function);

        return tool;
    }

    private String javaTypeToJsonType(Class<?> type) {
        if (type == String.class) {
            return "string";
        }
        if (type == Boolean.class || type == boolean.class) {
            return "boolean";
        }
        if (type == Integer.class || type == int.class) {
            return "integer";
        }
        if (type == Long.class || type == long.class) {
            return "integer";
        }
        if (type == Double.class || type == double.class) {
            return "number";
        }
        if (type == Float.class || type == float.class) {
            return "number";
        }
        return "object";
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        scan();
    }
}