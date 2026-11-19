package com.agent.sw;

import lombok.extern.slf4j.Slf4j;
import org.apache.poi.xwpf.usermodel.*;
import org.junit.jupiter.api.Test;

import java.io.FileInputStream;

@Slf4j
class DocInspectTest {

    @Test
    void inspect() throws Exception {
        String path = "D:/desktop/产品功能介绍(1).docx";

        try (FileInputStream in = new FileInputStream(path);
             XWPFDocument doc = new XWPFDocument(in)) {

            int paragraphs = 0, tables = 0, images = 0;

            for (IBodyElement elem : doc.getBodyElements()) {
                if (elem instanceof XWPFParagraph p) {
                    paragraphs++;
                    for (XWPFRun run : p.getRuns()) {
                        for (XWPFPicture pic : run.getEmbeddedPictures()) {
                            images++;
                            log.info("[图片] index={} 格式={} 大小={}KB",
                                    images,
                                    pic.getPictureData().suggestFileExtension(),
                                    pic.getPictureData().getData().length / 1024);
                        }
                    }
                } else if (elem instanceof XWPFTable t) {
                    tables++;
                    log.info("[表格] index={} 行={} 列={}",
                            tables, t.getRows().size(),
                            t.getRow(0).getTableCells().size());
                }
            }

            log.info("===== 统计 ===== 段落={} 表格={} 图片={} 总元素={}",
                    paragraphs, tables, images,
                    doc.getBodyElements().size());
        }
    }
}
