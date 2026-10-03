package com.agent.sw.core.rag;

import lombok.extern.slf4j.Slf4j;

import org.springframework.ai.document.Document;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
public class DocumentReader {
    @Autowired
    private DocxParser docxParser;
    
    /*
        * 文档解析入口：按扩展名分派到具体解析器
        * @param 
        * @return 统一产出 List<Piece>
        * */
    public List<Piece> read(Resource resource, String sourceName) {

        String name = sourceName == null ? "" : sourceName.toLowerCase();

        if (name.endsWith(".docx")) {
            return docxParser.parse(resource, sourceName);
        }

        // TODO: .pdf → PdfParser
        // TODO: .txt / .md → TextParser（或暂时用 Tika 兜底）

        throw new UnsupportedOperationException("暂不支持的文档格式: " + sourceName);
    }
}
