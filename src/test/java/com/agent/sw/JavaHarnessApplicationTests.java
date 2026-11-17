package com.agent.sw;

import com.agent.sw.core.llm.ImageDescriber;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.IOException;

@SpringBootTest
@Slf4j
class JavaHarnessApplicationTests {
    @Autowired
    private ImageDescriber imageDescriber;
    @Test
    void contextLoads() throws IOException {
    }
}
