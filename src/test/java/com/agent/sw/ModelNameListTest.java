package com.agent.sw;

import com.agent.sw.util.ModelListUtil;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

@SpringBootTest
@Slf4j
public class ModelNameListTest {
    @Autowired
    private ModelListUtil modelListUtil;
    @Test
    public void getModelNameList() {
        List<String> deepseek = modelListUtil.getModelListName("qwen", "");
        log.info("qwen:{}", deepseek);
    }
}
