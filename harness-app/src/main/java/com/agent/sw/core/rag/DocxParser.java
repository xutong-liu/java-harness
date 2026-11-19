package com.agent.sw.core.rag;

import lombok.extern.slf4j.Slf4j;
import org.apache.poi.xwpf.usermodel.*;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
@Component
@Slf4j
public class DocxParser {
    private static final int imagePrevTextNumber=250;
    /*
     * 解析 docx
     * @param resource 文档资源
     * @param sourceName 文件名（用于元数据）
     * @return 有序的 Piece 列表
     */
    public List<Piece> parse(Resource resource, String sourceName){
        List<Piece> pieces = new ArrayList<>();
        try(InputStream in = resource.getInputStream();
        XWPFDocument doc = new XWPFDocument(in);) {
//           用来记录前一部分的文本
            String prevText = "";
//           拿取所有元素，Word是由元素构成的
            for (IBodyElement elem : doc.getBodyElements()) {
//                拿取每一段
                if (elem instanceof XWPFParagraph p) {
                    // ---------- 段落 ----------
                    // 不同颜色或者字体样式的文本每一个自己独属一个run
                    for (XWPFRun run : p.getRuns()) {
                        // 先检查段落里的图片
                        for (XWPFPicture pic : run.getEmbeddedPictures()) {
                            XWPFPictureData data = pic.getPictureData();
                            pieces.add(
                                    new Piece.Image(
                                            data.getData(),
                                            data.suggestFileExtension(),
                                            prevText,
                                            null
                                    ));
                        }
                    }
                    String text = p.getText();
                    if (text != null && !text.isBlank()) {
                        pieces.add(new Piece.Text(text.trim()));
                        prevText = takeLastBest(text, imagePrevTextNumber);
                    }
                }
//                处理表格
                else if (elem instanceof XWPFTable table){
//                    转化为markdown格式
                    String markdown=toMarkdown(table);
                    int rows = table.getRows().size();
                    int cols = rows > 0 ? table.getRow(0).getTableCells().size() : 0;
                   pieces.add(new Piece.Table(markdown,prevText,rows,cols));
                }
            }
            // 第二遍：补 contextAfter
            pieces = fillContextAfter(pieces);
            log.info("[DOCX解析] source={} 共 {} 个片段", sourceName, pieces.size());
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        return  pieces;
    }
    /*
        * 取文本尾部最多maxLen字符
        * @param 原始完整文本，最大允许字符数
        * @return 处理后的邻近前文
        * */
    private String takeLastBest(String origin, int maxLen) {
        if (origin == null || origin.isBlank())
            return "";
        String s = origin.trim();
        if (s.length() <= maxLen)
            return s;


        int start = s.length();
        int len = 0;

        for (int i = s.length()-1; i >= 0; i--) {
            len++;
            if (isPunc(s.charAt(i))) {
                if (len > maxLen)
                    break;      // 超了就停（这句不要）
                start = i + 1;
            }
        }
        String result = s.substring(start).trim();

        //兜底：如果一句都没取到（比如超长无标点），退化成硬截
        if (result.isEmpty()) {
            return s.substring(s.length() - maxLen);
        }
        return result;
    }

    private boolean isPunc(char c) {
        return c == '。' || c == '！' || c == '？'
                || c == '；' || c == '：';
    }
    /*
     * 取文本头部最多maxLen字符
     * @param 原始完整文本，最大允许字符数
     * @return 处理后的邻近前文
     * */
    private String takeFirstBest(String origin, int maxLen) {
        if (origin == null || origin.isBlank())
            return "";
        String s = origin.trim();
        if (s.length() <= maxLen)
            return s;
//        拿取前250字符的完整句子
        String window = s.substring(0,maxLen);

        List<String> sentenceList = new ArrayList<>();
        int lastCut = 0;
        char[] puncs = {'。', '！', '？', '：'};
//        遍历整个字符
        for (int i = 0; i < window.length(); i++) {
            char ch = window.charAt(i);
            boolean isEnd = false;
            for (char p : puncs) {
                if (ch == p) {
                    isEnd = true;
                    break;
                }
            }
            if (isEnd) {
                String sen = window.substring(lastCut, i + 1).trim();
                sentenceList.add(sen);
                lastCut = i + 1;
            }
        }
        if (sentenceList.isEmpty()) {
            return "";
        }
        return String.join("", sentenceList).trim();
    }
    /*
        * 将表格转化为Markdown格式
        * @param 
        * @return
        * */
    private String toMarkdown(XWPFTable table){
        StringBuilder sb = new StringBuilder();
        List<XWPFTableRow> rows = table.getRows();
        for (int r = 0; r < rows.size(); r++){
            List<XWPFTableCell> cells = rows.get(r).getTableCells();
            sb.append("|");
            for (XWPFTableCell cell : cells) {
                String t = cell.getText().replaceAll("\\s+", " ").trim();
                sb.append(" ").append(t).append(" |");
            }
            sb.append("\n");
            if (r == 0) {
                sb.append("|");
                for (int c = 0; c < cells.size(); c++) sb.append(" --- |");
                sb.append("\n");
        }
    }
        return sb.toString();
    }
    /*
        * 给图片补 contextAfter
        * @param
        * @return
        * */
    private List<Piece> fillContextAfter(List<Piece> pieces) {
        List<Piece> result = new ArrayList<>(pieces.size());
        for (int i = 0; i < pieces.size(); i++) {
            Piece p = pieces.get(i);
//            如果是图片Piece
            if (p instanceof Piece.Image img) {
                String after = null;
//                遍历整个pieces
                for (int j = i + 1; j < pieces.size(); j++) {
//                    找下一个文本piece然后截取
                    if (pieces.get(j) instanceof Piece.Text t) {
                       after = takeFirstBest(t.text(), imagePrevTextNumber);
                        break;
                    }
                }
                result.add(new Piece.Image(img.bytes(), img.format(),
                        img.contextBefore(), after));
            } else {
                result.add(p);
            }
        }
        return result;
    }
}
