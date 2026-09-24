package com.agent.sw.core.rag;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
public class ChunkComposer {

    /** 相邻块重叠字符数 */
    private final int overlap;
    /** 小于此长度的块丢弃 */
    private final int minChunkSize;
    /** 最终块最大字符数（用于告警） */
    private final int maxChunkSize;

    public ChunkComposer(int maxChunkSize, int overlap, int minChunkSize) {
        this.maxChunkSize = maxChunkSize;
        this.overlap = overlap;
        this.minChunkSize = minChunkSize;
    }

    /**
     * 切好的片段 → Document 列表
     * @param pieces   切分结果
     * @param baseMeta 原始文档的元数据
     */
    public List<Document> compose(List<String> pieces, Map<String, Object> baseMeta) {

        List<Document> result = new ArrayList<>();
        if (pieces == null || pieces.isEmpty()) {
            return result;
        }

        //        处理overlap
        for (int i = 1; i < pieces.size(); i++) {
            String prev = pieces.get(i - 1);
            String cur = pieces.get(i);
            String head = prev.length() > overlap
                    ? prev.substring(prev.length() - overlap)
                    : prev;
            pieces.set(i, head + cur);
        }

        for (int i = 0; i < pieces.size(); i++) {
//                拿取切好的后的一个个chunk
            String trimmed = pieces.get(i).trim();
//                检查正文的长度是否小于最小标准,太小则丢弃
            if (trimmed.length() < minChunkSize)
                continue;
            // 保险：异常超大块要告警
            if (trimmed.length() > maxChunkSize) {
                log.warn("[切分] 出现超大块 {} 字符（上限 {}）", trimmed.length(), maxChunkSize);
            }
//                拿取元数据
            Map<String, Object> meta = new HashMap<String, Object>(baseMeta);
            meta.put("chunkIndex", i);
            meta.put("chunkLength", trimmed.length());
            result.add(new Document(trimmed, meta));
        }
        return result;
    }
}
