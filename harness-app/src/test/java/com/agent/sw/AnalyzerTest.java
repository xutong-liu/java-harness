package com.agent.sw;

import com.agent.sw.core.rag.keyword.LuceneKeywordIndex;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

/**
 * 测试类
 *
 * @author 刘旭彤
 * @since 2026-11-08
 */
@SpringBootTest
public class AnalyzerTest {
    @Autowired
    private LuceneKeywordIndex luceneKeywordIndex;

    @Test
    void testSearchChunk() throws Exception {
        List<Document> results =
                luceneKeywordIndex.searchChunk("项目都有什么功能？", 5);

        System.out.println("命中数量：" + results.size());

        for (Document doc : results) {
            System.out.println("来源：" + doc.getMetadata().get("source"));
            System.out.println("块序号：" + doc.getMetadata().get("chunkIndex"));
            System.out.println("关键词分数：" + doc.getMetadata().get("keywordScore"));
            System.out.println("内容：" + doc.getText());
            System.out.println("------------------------");
        }
    }

}

