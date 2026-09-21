package com.agent.tongagent.Service;

import com.agent.tongagent.core.agent.AbstractAgentService;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.TextStyle;
import java.util.Locale;
import java.util.Map;

@Service
public class DemoService extends AbstractAgentService {

    private static final String CITY = "洛阳";

    @Override
    protected String keyMemoryPrefix() {
        return "agent:demo:session:";
    }

    @Override
    protected int compressThreshold() {
        return 3000;
    }

    @Override
    protected String serviceName() {
        return "旅游业务";
    }

    @Override
    protected String systemPrompt() {
        String date = LocalDate.now().toString();
        String week = LocalDate.now().getDayOfWeek()
                .getDisplayName(TextStyle.FULL, Locale.CHINA);
        String time = LocalTime.now().withNano(0).toString();
        return "你是一名" + CITY + "旅游助手，负责回答用户关于" + CITY + "旅游的问题。\n"
                + "当前时间：" + date + " " + week + " " + time + "\n"
                + "你可以调用工具获取实时信息。调用工具时：\n"
                + "- 参数名必须与工具定义完全一致\n"
                + "- 参数值不要自行添加额外字符\n"
                + "- 用户提到\"今天\"\"明天\"\"后天\"时，请基于上面的当前时间推算\n"
                + "\n回答要简洁、准确，用中文回答。\n";
    }

    @Override
    protected Map<String, Object> outputSchema() {
        return null;              // 不要结构化
    }

    @Override
    protected String parseResult(String raw) {
        return raw;               // 原样返回
    }

    @Override
    protected String compressExtraPrompt() {
        return "";                // 不启用记忆，无需压缩要求
    }

    @Override
    protected boolean enableMemory() {
        return false;             // 单轮问答
    }

    @Override
    protected boolean enableRag() {
        return false;
    }

    @Override
    protected String keyUserMessagesPrefix() {
        return "agent:UserMessages:session:";
    }
}
