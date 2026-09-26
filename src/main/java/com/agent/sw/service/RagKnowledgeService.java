package com.agent.sw.service;




import com.agent.sw.core.rag.ChunkComposer;
import com.agent.sw.core.rag.DocumentReader;
import com.agent.sw.core.rag.ParagraphSplitter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;


import java.nio.file.Path;
import java.util.List;

@Service
@Slf4j
public class RagKnowledgeService{
    private final ChunkComposer composer;
    private final ParagraphSplitter splitter;
    private final DocumentReader reader;
    private final VectorStore vectorStore;
    public RagKnowledgeService(ChunkComposer composer, ParagraphSplitter splitter,
                               DocumentReader reader, VectorStore vectorStore) {
        this.composer = composer;
        this.splitter = splitter;
        this.reader = reader;
        this.vectorStore = vectorStore;
    }
    @Value("${agent.vector-store.path:${user.home}/.agent-switch/data/vector.json}")
    private String vectorStorePath;
/*
    * 用于把文档放到向量数据库里面
    * @param 
    * @return
    * */
    public int ingest(Resource resource, String sourceName) {
//        转化为文本
        Document doc = reader.read(resource, sourceName);
        // 切分
        List<String>  pieces = null;
        if (doc.getText() != null) {
            pieces = splitter.split(doc.getText(),0);
        }
        log.info("[RAG-切分] source={} 共 {} 块", sourceName, pieces.size());

        //  组装
        List<Document> chunks = composer.compose(pieces, doc.getMetadata());
        log.info("[RAG-组装] 过滤后 {} 块", chunks.size());

        // 入库（内部自动向量化）
        vectorStore.add(chunks);

        if (vectorStore instanceof SimpleVectorStore simple) {
            simple.save(Path.of(vectorStorePath).toFile());
            log.info("[RAG-入库] 已保存到本地文件: {}", vectorStorePath);
        } else {
            log.info("[RAG-入库] 写入 Milvus 完成");
        }
        return chunks.size();
    }
}
