package com.agent.sw.core.tool;


import cn.hutool.json.JSONObject;
import com.agent.sw.constant.GlobalConstant;
import com.agent.sw.core.annotation.AgentTool;
import com.agent.sw.core.annotation.ExecutionMode;
import com.agent.sw.core.annotation.PermissionDecision;
import com.agent.sw.core.annotation.ToolParam;

import lombok.extern.slf4j.Slf4j;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.stereotype.Component;
import org.springframework.util.ReflectionUtils;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.*;


@Component
@Slf4j
public class ToolScanner implements ApplicationContextAware, ApplicationRunner {
    @Autowired
    private ToolInvoker  toolInvoker;

    private ApplicationContext context;


    /*
     * 根据业务名称，拿取工具的schema格式信息
     * @param
     * @return
     * */
    private final Map<String, List<Map<String, Object>>> toolsByBiz = new HashMap<>();
    /*
        * 根据业务名字,拿取工具的名字
        * @param
        * @return
        * */

    private  final Map<String, List<String>> toolNamesByBiz = new HashMap<>();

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
            Object bean;
            try {
                bean = context.getBean(beanDefinitionName);
            } catch (Exception e) {
                continue;
            }
//            拿取对象的方法
            Class<?> targetClass = AopUtils.getTargetClass(bean);
            Method[] methods = ReflectionUtils.getAllDeclaredMethods(targetClass);
            for (Method tagetMethod : methods) {
//                找到方法中带有AgentTool的方法
                if (tagetMethod.isAnnotationPresent(AgentTool.class)) {
                    AgentTool annotation = tagetMethod.getAnnotation(AgentTool.class);
                    log.info("方法名称,{}", tagetMethod.getName());
                   log.info("工具名称，{}",annotation.toolName());
                   log.info("备注，{}",annotation.description());
                    log.info("归属业务 {}",annotation.biz());
                    log.info("权限为： {}",annotation.biz());
//                    判断此工具的返回值是否为模型能够理解的字符串类型
                    if (tagetMethod.getReturnType() != String.class) {
                        throw new IllegalStateException("工具方法必须返回 String: " + tagetMethod.getName());
                    }

                    Map<String, Object> schema = buildSchema(tagetMethod);

//                    存入工具的的执行模式
                    ExecutionMode model = annotation.model();
                    //存入此工具的执行权限
                    PermissionDecision toolPermission = annotation.permission();

//                    存业务名称，根据业务名称找到对应工具的信息
                    toolsByBiz.computeIfAbsent(annotation.biz(), k -> new ArrayList<>()).add(schema);

//                    存业务名称，根据业务名称找到对应工具的名字
                    toolNamesByBiz.computeIfAbsent(annotation.biz(), k -> new ArrayList<>()).add(annotation.toolName());

//                    存工具的使用手册(告诉java程序如何使用)
                    toolInvoker.register(annotation.toolName(),
                            args -> invokeByReflection(bean, tagetMethod, args),model,toolPermission);
                }
            }
        }
    }
    /*
        * 按业务名拿工具清单，并排除指定工具
        * @param 
        * @return
        * */
    public List<Map<String, Object>> getToolDefinitions(String biz, List<String> excludeToolNames) {
        List<Map<String, Object>> result = new ArrayList<>();
        result.addAll(toolsByBiz.getOrDefault("default", Collections.emptyList()));
        result.addAll(toolsByBiz.getOrDefault(biz, Collections.emptyList()));

        // 不向模型提供 DENY 工具。
        result.removeIf(tool -> {
            String toolName = extractToolNameFromSchema(tool);

            PermissionDecision permission =
                    toolInvoker.getToolPermission(toolName);

            return permission == PermissionDecision.DENY;
        });


        if (excludeToolNames == null || excludeToolNames.isEmpty()) {
            return result;
        }
        // 过滤（内部还是得解析，但只在一处）
        result.removeIf(t -> excludeToolNames.contains(extractToolNameFromSchema(t)));
        return result;
    }
/*
    * 从工具 schema 中提取工具名
    * @param 
    * @return
    * */
    private String extractToolNameFromSchema(Map<String, Object> t) {
        if (t == null) {
            return "";
        }
        Object function = t.get("function");
        if (!(function instanceof Map)) {
            return "";
        }
        Object name = ((Map<String, Object>) function).get("name");
        return name == null ? "" : name.toString();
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
    /*
     *根据反射拿到方法参数，并调用
     * @param 对象实例，方法，形参
     * @return 调用后返回结果
     * */
    public String invokeByReflection(Object bean, Method method, JSONObject args){
//        拿到方法的形参
        Parameter[] parameters = method.getParameters();
//        用来存储形参
        Object[] values = new Object[parameters.length];
//        遍历整个形参数组
        for (int i = 0; i < parameters.length; i++) {
            ToolParam tp = parameters[i].getAnnotation(ToolParam.class);
            if (tp == null) continue;
//            拿形参的name和类型
            String name = tp.name();
            Class<?> type  = parameters[i].getType();

            if (type == String.class) {
                values[i] = args.getStr(name);
            } else if (type == int.class || type == Integer.class) {
                values[i] = args.getInt(name);
            } else if (type == long.class || type == Long.class) {
                values[i] = args.getLong(name);
            } else if (type == double.class || type == Double.class) {
                values[i] = args.getDouble(name);
            } else if (type == boolean.class || type == Boolean.class) {
                values[i] = args.getBool(name);
            } else {
                values[i] = args.get(name);   // 兜底
            }
        }
//        执行对于的方法
        try {
            return (String) method.invoke(bean, values);
        } catch (InvocationTargetException e) {
            // 反射会包装一层，要拆出真实异常
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            return GlobalConstant.TOOL_ERROR_PREFIX+"工具执行失败 " + cause.getMessage();
        } catch (Exception e) {
            return GlobalConstant.TOOL_ERROR_PREFIX+"工具执行失败 " + e.getMessage();
        }

    }
    /*
        * 调用方法往toolNamesByBiz里面存入东西
        * @param
        * @return
        * */
    public List<String> getToolNamesByBiz(String biz) {
        List<String> result = new ArrayList<>();
        result.addAll(toolNamesByBiz.getOrDefault("default", Collections.emptyList()));
        result.addAll(toolNamesByBiz.getOrDefault(biz, Collections.emptyList()));
        return result;
    }
}