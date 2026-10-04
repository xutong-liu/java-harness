package com.agent.sw.core.llm;

import com.agent.sw.mapper.LlmConfigMapper;
import com.agent.sw.model.LlmConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
@Slf4j
public class LlmConfigStore {

    /** 全局业务的 key（biz 为空串） */
    public static final String GLOBAL_BIZ = "";

    private final LlmConfigMapper mapper;


    public LlmConfigStore(LlmConfigMapper mapper) {
        this.mapper = mapper;
    }
    /*
        * 根据业务和模型的类型来取去模型的配置信息
        * @param 
        * @return
        * */
    public LlmConfig get(String biz, String slot) {
        String b = (biz == null || biz.isBlank()) ? GLOBAL_BIZ : biz;
        //  查库
        LlmConfig cfg = mapper.select(b, slot);
        if (cfg == null) {
            throw new IllegalStateException(
                    "模型未配置：biz=" + b + ", slot=" + slot
                            + "。请先在设置中配置模型。");
        }
        log.info("[配置] 加载 biz={} slot={} provider={} model={}",
                b, slot, cfg.getProvider(), cfg.getModel());
        return cfg;
    }
    
    /*
        * 取全局 chat 配置
        * @param 
        * @return
        * */
    public LlmConfig getChat() {
        return get(GLOBAL_BIZ, ModelSlot.CHAT);
    }

}
