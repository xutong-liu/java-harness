package com.agent.sw.core.rag;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.regex.Pattern;

@Slf4j
public class ParagraphSplitter  {
    private final int splitLimit;
    //   分隔符优先级数组
private static final String[] SEPARATORS = {
        "\n\n",   // 段落
        "\n",     // 行
        "。",     // 句号
        "！",     // 感叹号
        "？",     // 问号
        "；",     // 分号
        "，",     // 中文逗号
        ",",      // 英文逗号
        " ",      // 空格
        "\t"      // 制表符
};

    public ParagraphSplitter(int overlap, int maxChunkSize) {
        splitLimit = Math.max(1, maxChunkSize - overlap);
    }

    /*
        * 递归切chunk,按照符号优先级,level用来表示当前的优先级
        * @param 
        * @return
        * */
    public List<String> split(String text, int level) {
//      如果达到了chunk长度要求则直接返回
        if (text.length() <= splitLimit) {
            return List.of(text);
        }
//        所有分隔符都试过了，硬切兜底
        if (level>= SEPARATORS.length) {
            return hardSplit(text);
        }
//         用当前级分隔符切
        String sep = SEPARATORS[level];
        String[] parts = text.split(Pattern.quote(sep));
//      如果当前分隔符切不动，递归换下一等级的分割符
        if(parts.length<=1){
            return split(text,level+1);
        }
//      遍历整个parts，如果合格则放到result，不合格则继续递归下一级切分
        List<String> result =new ArrayList<>();
        StringBuilder buf = new StringBuilder();
        for (String part : parts) {
//            补充分隔符，增强语义
            String withSep  = (part + sep).trim();
            if (withSep .isEmpty()) {
                continue;
            }
//            如果单个chunk都大于最大值，则递归切割再加入result
            if(withSep.length() > splitLimit){
                if (!buf.isEmpty()) {
                    result.add(buf.toString());
                    buf.setLength(0);
                }
                result.addAll(split(withSep, level + 1));
                continue;
            }
//            如果缓冲区不为空，且加上下一个chunk大于最大值
//            则先把缓冲区给存入，再清空缓冲区
            if(!buf.isEmpty() && buf.length()+withSep.length()>splitLimit ){
                result.add(buf.toString());
                buf.setLength(0);
            }
            buf.append(withSep);
        }
//        循环结束看看缓冲区里面是否还有数据
        if (buf.length() > 0)
            result.add(buf.toString());
        return result;
    }
/*
    * 使用硬切来兜底
    * @param
    * @return
    * */
    private List<String> hardSplit(String text) {
        List<String> out = new ArrayList<>();
        int step = splitLimit;
//        遍历整个文本，
        for (int i = 0; i < text.length(); i += step) {
//            预防超边界
            int end = Math.min(i + splitLimit, text.length());
            out.add(text.substring(i, end));
            if (end == text.length())
                break;
        }
        return out;
    }
}
