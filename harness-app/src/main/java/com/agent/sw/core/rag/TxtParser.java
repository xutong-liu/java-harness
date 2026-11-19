package com.agent.sw.core.rag;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@Slf4j
public class TxtParser {

    public List<Piece> parse(Resource resource, String sourceName) {
        // 用 Tika 读取 TXT 内容
        TikaDocumentReader tikaReader = new TikaDocumentReader(resource);
        List<Document> documents = tikaReader.get();

        // 把读取出的文本合并
        String text = documents.stream()
                .map(document -> document.getText())
                //过滤出不为空的document
                .filter(content -> content != null && !content.isBlank())
                .reduce((first, second) -> first + "\n" + second)
                .orElse("");

        if (text.isBlank()) {
            log.warn("[TXT解析] 文件内容为空: {}", sourceName);
            return List.of();
        }

        log.info("[TXT解析] source={} 字符数={}", sourceName, text.length());

        // 转成项目统一使用的 Piece 类型
        return List.of(new Piece.Text(text));
    }
}