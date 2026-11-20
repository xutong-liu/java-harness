package com.agent.sw.document;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import java.util.List;

@Slf4j
@Component
public class DocumentReader {
    @Autowired
    private DocxParser docxParser;
    @Autowired
    private PdfParser pdfParser;
    @Autowired
    private TxtParser txtParser;

    /*
        * 文档解析入口：按扩展名分派到具体解析器
        * @param 
        * @return 统一产出 List<Piece>
        * */
    public List<Piece> read(Resource resource, String sourceName) {

        String name = sourceName == null ? "" : sourceName.toLowerCase();
        //word的解析
        if (name.endsWith(".docx")) {
            return docxParser.parse(resource, sourceName);
        }
        //pdf的解析
        if (name.endsWith(".pdf")) {
            return pdfParser.parse(resource, sourceName);
        }
        // txt文本的解析9
        if (name.endsWith(".txt")) {
            return txtParser.parse(resource, sourceName);
        }
        throw new UnsupportedOperationException("暂不支持的文档格式: " + sourceName);
    }
}
