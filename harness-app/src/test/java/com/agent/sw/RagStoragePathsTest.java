package com.agent.sw;

import com.agent.sw.config.RagConfig;
import com.agent.sw.core.rag.keyword.LuceneKeywordIndex;
import com.agent.sw.core.rag.vector.BizVectorStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RagStoragePathsTest {

    @Test
    void writesAndSearchesBothIndexesInConfiguredDirectories(@TempDir Path tempDir) {
        Path vectorDir = tempDir.resolve("向量数据");
        Path keywordDir = tempDir.resolve("关键词索引");
        EmbeddingModel embeddingModel = mock(EmbeddingModel.class);
        when(embeddingModel.embed(anyString())).thenReturn(new float[]{1.0f, 0.0f});

        new ApplicationContextRunner()
                .withUserConfiguration(RagConfig.class, BizVectorStore.class, LuceneKeywordIndex.class)
                .withBean(EmbeddingModel.class, () -> embeddingModel)
                .withPropertyValues(
                        "agent.vector-store.type=biz",
                        "rag.storage.vector-dir=" + vectorDir,
                        "rag.storage.keyword-index-dir=" + keywordDir
                )
                .run(context -> {
                    var vectors = context.getBean(BizVectorStore.class);
                    var keywords = context.getBean(LuceneKeywordIndex.class);
                    vectors.add(List.of(new Document("洛阳旅游攻略", Map.of(
                            "source", "攻略.txt",
                            "chunkIndex", 0
                    ))));

                    assertThat(vectorDir.resolve("攻略.txt.json")).isRegularFile();
                    assertThat(keywordDir).isDirectory();

                    var request = SearchRequest.builder().query("洛阳").topK(1).build();
                    assertThat(vectors.similaritySearch(request)).singleElement().satisfies(hit ->
                            assertThat(hit.getMetadata())
                                    .containsEntry("source", "攻略.txt")
                                    .containsEntry("chunkIndex", 0)
                                    .doesNotContainKey("biz"));
                    assertThat(keywords.searchChunk("洛阳", 1)).singleElement().satisfies(hit ->
                            assertThat(hit.getMetadata())
                                    .containsEntry("source", "攻略.txt")
                                    .containsEntry("chunkIndex", 0));
                });
    }
}
