package com.agent.sw.service;




import com.agent.sw.core.llm.ImageDescriber;
import com.agent.sw.core.rag.ChunkComposer;
import com.agent.sw.core.rag.DocumentReader;
import com.agent.sw.core.rag.ParagraphSplitter;
import com.agent.sw.core.rag.Piece;
import com.agent.sw.util.BizContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;


import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
public class RagKnowledgeService{
    private final ChunkComposer composer;
    private final ParagraphSplitter splitter;
    private final DocumentReader reader;
    private final VectorStore vectorStore;
    private final ImageDescriber imageDescriber;
    public RagKnowledgeService(ChunkComposer composer, ParagraphSplitter splitter,
                               DocumentReader reader, VectorStore vectorStore, ImageDescriber imageDescriber) {
        this.composer = composer;
        this.splitter = splitter;
        this.reader = reader;
        this.vectorStore = vectorStore;
        this.imageDescriber = imageDescriber;
    }
    @Value("${agent.vector-store.path:${user.home}/.agent-switch/data/vector.json}")
    private String vectorStorePath;
/*
    * 用于把文档放到向量数据库里面
    * @param 
    * @return
    * */
    public int ingest(String biz,Resource resource, String sourceName) {
        BizContext.set(biz);
        try {
//            解析
            List<Piece> pieces = reader.read(resource, sourceName);
            log.info("[RAG-解析] source={} 共 {} 个片段", sourceName, pieces.size());
            //按类型分流处理
            List<Document> chunks = new ArrayList<>();
//            记录全部文本
            StringBuilder textBuf = new StringBuilder();
            int chunkIndex = 0;
            for (Piece piece : pieces) {
//                如果是文本类型的
                if(piece instanceof Piece.Text text){
                    textBuf.append(text.text()).append("\n");
                }
//                如果遇到图片或者是表格
                else{
//                    先把前面收集到的文本给处理掉，保证图片和表格信息的独立性
                    if (textBuf.length() > 0) {
                        chunkIndex = flushText(chunks, textBuf.toString(),
                                sourceName, chunkIndex);
                        textBuf.setLength(0);
                    }
//                    单独处理表格
                    if(piece instanceof Piece.Table table){
                        chunkIndex = addTable(chunks,table, sourceName, chunkIndex);
                    }
//                    单独处理图片
                    else if(piece instanceof Piece.Image img){
                        chunkIndex = addImage(chunks, img, sourceName, chunkIndex);
                    }
                }
            }

            //最后别忘了 flush 剩余的文本
            if (textBuf.length() > 0) {
                chunkIndex = flushText(chunks, textBuf.toString(), sourceName, chunkIndex);
            }
            log.info("[RAG-组装] 共 {} 个 chunk（文本/表格/图片）", chunks.size());
            //入库
            vectorStore.add(chunks);
            return chunks.size();
        } finally {
            BizContext.clear();
        }
    }
    /*
    * 处理文本数据
    * @param
    * @return
    * */
    private int flushText(List<Document> chunks, String text, String sourceName, int startIndex) {
//        切分这个文本
        List<String> pieces = splitter.split(text, 0);
        Map<String, Object> meta = baseMeta(sourceName, "text");
//        组装切好的pieces和对应的元数据
        List<Document> docs = composer.compose(pieces, meta);
        for (Document d : docs) {
            d.getMetadata().put("chunkIndex", startIndex++);
            d.getMetadata().put("chunkLength",d.getText().length());
            chunks.add(d);
        }
        return startIndex;
    }

    /*
        * 处理表格数据
        * @param 
        * @return
        * */
    private int addTable(List<Document> chunks, Piece.Table tb, String sourceName, int startIndex) {
        String embedText= (tb.contextBefore() == null ? "" : tb.contextBefore())
                + "\n" + tb.markdown();

//        组装元数据
        Map<String, Object> meta = baseMeta(sourceName, "table");
        meta.put("chunkIndex", startIndex);
        meta.put("rows", tb.rows());
        meta.put("cols", tb.cols());
        meta.put("contextBefore", tb.contextBefore());
        meta.put("embeddingText", embedText);
        chunks.add(new Document(tb.markdown(), meta));
        return startIndex + 1;
    }
    /*
        * 处理图片数据
        * @param
        * @return
        * */
    private int addImage(List<Document> chunks, Piece.Image img,
                         String sourceName, int index) {
        String desc;
        try {
//            调取模型图片api
            desc = imageDescriber.describe(img.bytes(), img.format(),
                    img.contextBefore(), img.contextAfter());
        } catch (Exception e) {
            log.warn("[RAG-图片] 描述失败，跳过: {}", e.getMessage());
            return index;
        }
        if (desc == null || desc.isBlank()) {
            log.warn("[RAG-图片] 描述为空，跳过");
            return index;
        }

        String text = "【图片描述】" + desc;
        // embedding 用的文本：前文 + 描述
        String embedText = (img.contextBefore() == null ? "" : img.contextBefore())
                + "\n" + text;

        Map<String, Object> meta = baseMeta(sourceName, "image");
        meta.put("chunkIndex", index);
        meta.put("format", img.format());
        meta.put("contextBefore", img.contextBefore());
        meta.put("contextAfter", img.contextAfter());
        meta.put("embeddingText", embedText);

        chunks.add(new Document(text, meta));
        return index + 1;
    }
    private Map<String, Object> baseMeta(String sourceName, String type) {
        Map<String, Object> meta = new HashMap<>();
        meta.put("source", sourceName);
        meta.put("type", type);
        return meta;
    }
}
