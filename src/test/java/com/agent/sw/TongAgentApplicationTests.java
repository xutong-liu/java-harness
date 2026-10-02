package com.agent.sw;

import cn.hutool.json.JSONUtil;
import com.agent.sw.core.annotation.AgentTool;
import com.agent.sw.core.llm.ImageDescriber;
import com.agent.sw.core.tool.ToolScanner;
import com.agent.sw.properties.AgentTextProperties;
import com.agent.sw.tools.KnowledgeTool;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

@SpringBootTest
@Slf4j
class TongAgentApplicationTests {
    @Autowired
    private ImageDescriber  imageDescriber;
    @Test
    void contextLoads() throws IOException {
        byte[] bytes = Files.readAllBytes(Path.of("D:/desktop/picture/materials/1328053_waifu2x_2x_3n_png.png"));
        String content = imageDescriber.chatWithImage(bytes, "png");
        System.out.println(content);
    }
}
