package com.agent.sw;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.UUID;

/**
 * TODO：填写这个类的功能说明
 *
 * @author 刘旭彤
 * @since 2026-10-22
 */
@Slf4j
public class UuidTest {
    @Test
    void uuidTest() {
        UUID uuid = UUID.randomUUID();
        log.info("uuid: {}", uuid);
    }
}
