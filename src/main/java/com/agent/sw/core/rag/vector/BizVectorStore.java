package com.agent.sw.core.rag.vector;

import com.agent.sw.core.rag.Scored;
import com.agent.sw.core.rag.keyword.LuceneKeywordIndex;
import com.agent.sw.util.BizContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Stream;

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
    @Autowired
    private LuceneKeywordIndex  luceneKeywordIndex;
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
        //先写向量json
        try {
            // 组装成 { "source": xxx, "chunks": [...] }
            Map<String, Object> root = new LinkedHashMap<>();
            root.put("source", source);
            List<Map<String, Object>> chunks = new ArrayList<>();
            for (Document doc : docs) {
                Map<String, Object> c = new LinkedHashMap<>();
                c.put("text", doc.getText());
                //      将内容向量化
                String embedSource = String.valueOf(
                        doc.getMetadata().getOrDefault("embeddingText", doc.getText()));
                c.put("embedding", toList(embeddingModel.embed(embedSource)));
                c.put("metadata", doc.getMetadata());
                chunks.add(c);
            }
            root.put("chunks", chunks);
            mapper.writerWithDefaultPrettyPrinter().writeValue(file.toFile(), root);
        } catch (Exception e) {
            throw new RuntimeException("写入向量文件失败: " + file, e);
        }

        //写关键词索引
        try {
            luceneKeywordIndex.indexDocument(source, docs);
        } catch (Exception e) {
            throw new RuntimeException(
                    "关键词索引写入失败，向量 JSON 已写入。source=" + source,
                    e
            );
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
        // 从threadlocal里面拿取业务名字
        String biz = BizContext.get();
        if (biz == null || biz.isBlank()) {
            throw new IllegalStateException("BizContext 未设置");
        }
//        找到对应业务的目录
        Path bizDir = baseDir.resolve(biz);
        if (!Files.exists(bizDir)) {
            log.info("[向量库] 业务目录不存在: {}", bizDir);
            return List.of();
        }

        //将关键字向量化
        float[] queryVec = embeddingModel.embed(request.getQuery());

        List<Scored> scoreds = new ArrayList<>();
        try (Stream<Path> files = Files.list(bizDir)){
            for (Path file : files.filter(Files::isRegularFile)
                    .filter(p -> p.toString().endsWith(".json"))
                    .toList()) {
                scoreds.addAll(scoreFile(file, queryVec));
            }
        } catch (IOException e) {
            throw new RuntimeException("检索失败: " + bizDir, e);
        }
//        如果topk不指定值,就默认3
        int topK = request.getTopK() > 0 ? request.getTopK() : 3;
//        相似度下限（只返回相似度 >= 这个值的 chunk）
        double threshold = request.getSimilarityThreshold();

        return scoreds.stream()
                .filter(s->threshold<=0||s.similarity()>=threshold)
//                根据相似度从大到小排序
                .sorted(Comparator.comparingDouble(Scored::similarity).reversed())
//                拿取前面几个
                .limit(topK)
//                转为成document列表
                .map(s -> toDocument(s, biz))
                .toList();
    }

    /*
        * 读取一个文件json文件，逐条算相似度
        * @param 
        * @return
        * */
    private List<Scored> scoreFile(Path file, float[] queryVec) {
        try {
        // 将json文件反序列化为map
            Map<String, Object> root = mapper.readValue(file.toFile(), Map.class);
            String source = String.valueOf(root.get("source"));
        // 拿取每一个chunk
            List<Map<String, Object>> chunks = (List<Map<String, Object>>) root.get("chunks");

            List<Scored> result = new ArrayList<>();
            for (Map<String, Object> chunk : chunks) {
//         拿取每一个chunk的维度数组
                List<Number> emb = (List<Number>) chunk.get("embedding");
//                数组里面每一个维度的具体数字
                float[] vec = new float[emb.size()];
                for (int i = 0; i < emb.size(); i++) {
                    vec[i] = emb.get(i).floatValue();
                }
                double sim = cosine(queryVec, vec);
                result.add(
                        new Scored(
                        String.valueOf(chunk.get("text")),
                        (Map<String, Object>) chunk.getOrDefault("metadata", Map.of()),
                        source,
                                sim)
                );
            }
            return result;
        }catch (Exception e) {
            log.warn("[向量库] 读取失败: {}", file, e);
            return List.of();
        }
    }
    /*
        * 转成 Spring AI 的 Document（带相似度）
        * @param
        * @return
        * */
    private Document toDocument(Scored s, String biz) {
        Map<String, Object> meta = new LinkedHashMap<>(s.metadata());
        meta.put("source", s.source());
        meta.put("biz", biz);
        meta.put("similarity",s.similarity());
        return new Document(s.text(), meta);
    }
    /*
        * 计算余弦相似度
        * @param
        * @return
        * */
    private double cosine(float[] a, float[] b) {
        double dot = 0, na = 0, nb = 0;
        int len = Math.min(a.length, b.length);
        for (int i = 0; i < len; i++) {
            dot += a[i] * b[i];
            na += a[i] * a[i];
            nb += b[i] * b[i];
        }
        if (na == 0 || nb == 0) return 0;
        return dot / (Math.sqrt(na) * Math.sqrt(nb));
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
