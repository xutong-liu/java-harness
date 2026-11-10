package com.agent.sw;

import com.agent.sw.core.rag.keyword.LuceneKeywordIndex;
import com.agent.sw.util.BizContext;
import org.apache.lucene.analysis.TokenStream;
import org.apache.lucene.analysis.cjk.CJKAnalyzer;
import org.apache.lucene.analysis.tokenattributes.CharTermAttribute;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.IOException;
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
        // 指定要搜索的业务目录
        BizContext.set("对话助手");

        try {
            // luceneKeywordIndex 使用你测试类中已有的对象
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
        } finally {
            // BizContext 基于 ThreadLocal，用完需要清理
            BizContext.clear();
        }
    }

}

