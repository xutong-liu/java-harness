package com.agent.sw.core.rag;

import com.agent.sw.util.BizContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
@ConditionalOnProperty(name = "agent.vector-store.type", havingValue = "biz")
@Slf4j
public class BizVectorStore implements VectorStore {

    private final EmbeddingModel embeddingModel;

    private final Path baseDir = Path.of(
            System.getProperty("user.home"), ".agent-switch", "data", "vectors");

    private final ObjectMapper mapper = new ObjectMapper();

    public BizVectorStore(EmbeddingModel embeddingModel) {
        this.embeddingModel = embeddingModel;
    }
/*
    * 添加本地的json向量数据库
    * @param
    * @return
    * */
    @Override
    public void add(List<Document> documents) {
        if (documents == null || documents.isEmpty()) {
            return;
        }

        // 拿当前业务
        String biz = BizContext.get();
        if (biz == null || biz.isBlank()) {
            throw new IllegalStateException("BizContext 未设置，无法确定写入哪个业务目录");
        }
        // 根据业务名字建目录
        Path bizDir = baseDir.resolve(biz);
        try {
            Files.createDirectories(bizDir);
        } catch (IOException e) {
            throw new RuntimeException("创建业务目录失败: " + bizDir, e);
        }
        //按 source 分组
        Map<String, List<Document>> bySource = new LinkedHashMap<>();
        for (Document doc : documents) {
        // 拿取pdf的名称
            String source = String.valueOf(
                    doc.getMetadata().getOrDefault("source", "unknown"));
            // 先判断有没有这个pdf的名字，有了直接把doc存入，没有先创建列表再存入
            if (!bySource.containsKey(source)) {
                bySource.put(source, new ArrayList<>());
            }
            List<Document> list = bySource.get(source);
            list.add(doc);
        }
        for (Map.Entry<String, List<Document>> entry : bySource.entrySet()) {
            String source = entry.getKey();
            Path file = bizDir.resolve(safeFileName(source) + ".json");
            writeJson(file, source, entry.getValue());
            log.info("[向量库] 写入 {}/{} 共 {} 块", biz, source, entry.getValue().size());
        }
    }
/*
    * 在指定目录下写对应业务的每个pdf json向量数据库
    * @param
    * @return
    * */
    private void writeJson(Path file, String source, List<Document> docs) {
       try {
            // 组装成 { "source": xxx, "chunks": [...] }
            Map<String, Object> root = new LinkedHashMap<>();
            root.put("source", source);
               List<Map<String, Object>> chunks = new ArrayList<>();
            for (Document doc : docs) {
            Map<String, Object> c = new LinkedHashMap<>();
              c.put("text", doc.getText());
            //      将内容向量化
              c.put("embedding",toList(embeddingModel.embed(doc.getText())));
              c.put("metadata", doc.getMetadata());
              chunks.add(c);
            }
            root.put("chunks", chunks);
            mapper.writerWithDefaultPrettyPrinter().writeValue(file.toFile(), root);
       } catch (Exception e) {
           throw new RuntimeException("写入向量文件失败: " + file, e);
       }
    }
/*
    * 将向量类数组封装为列表集合
    * @param 
    * @return
    * */
     private List<Float> toList(float[] arr) {
            List<Float> list = new ArrayList<>(arr.length);
            for (float f : arr)
                list.add(f);
            return list;
        }
        
        /*
     * 清洗文件名：Windows 不允许 \ / : * ? " < > |
     */
    private String safeFileName(String name) {
        if (name == null || name.isBlank()) {
            return "unknown";
        }
        return name.replaceAll("[\\\\/:*?\"<>|]", "_");
    }


    /*
        * 根据业务选择出相似度比较高的document
        * @param 
        * @return
        * */
    @Override
    public List<Document> similaritySearch(SearchRequest request) {
        // TODO 第4步填
        BizContext.get()
        return List.of();
    }

    @Override
    public void delete(List<String> ids) {
        // TODO 第5步填（按 chunk id 删，用不到可先空着）
    }


    @Override
    public void delete(String filterExpression) {
        // TODO 第5步填（按 source 删文件）
    }
    @Override
    public void delete(Filter.Expression filterExpression) {

    }

}
