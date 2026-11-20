package com.agent.sw.document;


/*
 * 文档解析出的「结构化片段」
 * docx / pdf 解析器都产出这个，后续流程统一处理
 */
public sealed interface Piece {

    /* 段落文本 */
    record Text(String text) implements Piece {}

    /* 表格：整块不切分，markdown 保持结构，contextBefore 是前一段说明文字 */
    record Table(String markdown,
                 String contextBefore,
                 int rows,
                 int cols) implements Piece {}

    /* 图片：bytes + 格式，contextBefore/After 是前后文，用于生成带上下文的描述 */
    record Image(byte[] bytes,
                 String format,
                 String contextBefore,
                 String contextAfter) implements Piece {}
}
