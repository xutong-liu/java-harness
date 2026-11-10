package com.agent.sw.core.rag.keyword;

import com.agent.sw.util.BizContext;
import org.apache.lucene.analysis.TokenStream;
import org.apache.lucene.analysis.cjk.CJKAnalyzer;
import org.apache.lucene.analysis.tokenattributes.CharTermAttribute;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.StoredField;
import org.apache.lucene.document.StringField;
import org.apache.lucene.document.TextField;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.index.Term;
import org.apache.lucene.search.*;
import org.apache.lucene.store.Directory;
import org.apache.lucene.store.FSDirectory;
import org.springframework.ai.document.Document;
import org.springframework.stereotype.Component;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * 用于关键字索引
 *
 * @author 刘旭彤
 * @since 2026-11-08
 */

@Component
public class LuceneKeywordIndex {

    /*
    * 关键词索引根目录
    * */
    private static final Path indexBasePath  =
            Path.of(System.getProperty("user.home"), ".agent-switch", "data","keyword-index");

    /*
        * 把文档chunk写入关键词索引
        * @param 
        * @return
        * */
    public void addChunk(/*chunk数据*/){

    }

    /*
        * 根据用户的问题检索相关的chunk
        * @param
        * @return
        * */
    public List<Document> searchChunk(String query, int topK){

        //检查用户的问题和返回数量
        if(query == null||query.isBlank()){
            return List.of();
        }

        if(topK<=0){
            throw new IllegalArgumentException("topK 必须大于 0");
        }

        //获取当前的业务
        String biz = BizContext.get();

        if (biz == null || biz.isBlank()) {
            throw new IllegalStateException(
                    "BizContext 未设置，无法确定搜索哪个业务的索引"
            );
        }

        if (biz.equals(".")
                || biz.equals("..")
                || biz.contains("/")
                || biz.contains("\\")) {
            throw new IllegalArgumentException(
                    "非法的业务名称：" + biz
            );
        }

        // 确定当前业务的关键词索引目录
        Path bizIndexPath = indexBasePath.resolve(biz);

        // 当前业务还没建过索引，直接返回空列表
        if (!Files.isDirectory(bizIndexPath)) {
            return List.of();
        }

        try (
                // 打开业务对应的索引目录
                Directory directory = FSDirectory.open(bizIndexPath);

                // 和写入索引时使用相同的分析器
                CJKAnalyzer analyzer = new CJKAnalyzer()
        ){
            // 文件夹存在，但里面还没有有效索引
            if (!DirectoryReader.indexExists(directory)) {
                return List.of();
            }

            // 分析用户问题，得到要查询的词项
            Set<String> terms = new LinkedHashSet<>();

            try(
                    TokenStream tokenStream  = analyzer.tokenStream("text",query)
            )
            {

                //把用户问题拆好放进集合里面

                CharTermAttribute termAttribute =
                        tokenStream.addAttribute(CharTermAttribute.class);

                tokenStream.reset();

                while (tokenStream.incrementToken()) {
                    terms.add(termAttribute.toString());
                }

                tokenStream.end();
            } catch (IOException e) {
                throw new RuntimeException(e);
            }

            // 分析后没有可搜索的词项
            if (terms.isEmpty()) {
                return List.of();
            }

            // 第一版限制查询词项数量，避免问题过长导致布尔查询子句过多
            if (terms.size() > 128) {
                throw new IllegalArgumentException(
                        "搜索词项过多，请缩短查询内容"
                );
            }

            // 5. 将词项组装成查询条件
            BooleanQuery.Builder queryBuilder = new BooleanQuery.Builder();

            for (String term : terms) {

                //BooleanClause.Occur.SHOULD保证查询的chunk为并行关系
                queryBuilder.add(
                        new TermQuery(new Term("text", term)),
                        BooleanClause.Occur.SHOULD
                );
            }

            BooleanQuery luceneQuery = queryBuilder.build();

            // 6. 读取索引并搜索
            try (DirectoryReader reader = DirectoryReader.open(directory)) {

                IndexSearcher searcher = new IndexSearcher(reader);

                // 搜索相关 chunk，最多取 topK 条
                TopDocs topDocs = searcher.search(luceneQuery, topK);

                List<Document> results = new ArrayList<>();

                // Lucene 9 推荐使用 storedFields 取回保存的字段
                var storedFields = searcher.storedFields();

                for (ScoreDoc hit : topDocs.scoreDocs) {

                    // 取回命中的 Lucene Document
                    org.apache.lucene.document.Document luceneDoc =
                            storedFields.document(hit.doc);

                    String source = luceneDoc.get("source");
                    String text = luceneDoc.get("text");

                    Number chunkIndex =
                            luceneDoc.getField("chunkIndex").numericValue();

                    // 组装成你项目中使用的 Spring AI Document
                    Map<String, Object> metadata = new LinkedHashMap<>();

                    metadata.put("source", source);
                    metadata.put("chunkIndex", chunkIndex.intValue());

                    // 这是 Lucene 关键词相关性分数
                    metadata.put("keywordScore", hit.score);

                    results.add(new Document(text, metadata));
                }

                return results;
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    /*
        * 为指定文档的所有chunk建立关键词索引
        * @param 
        * @return
        * */
    public void indexDocument(String source, List<Document> docs) throws IOException {

        //1、获取当前的业务的名字
        String biz = BizContext.get();

        if (biz == null|| biz.isEmpty()){
            throw new IllegalStateException(
                    "BizContext 未设置，无法建立关键词索引");
        }

        // 业务名称只用于目录名称，不能包含路径
        if (biz.equals(".") || biz.equals("..") || biz.contains("/") || biz.contains("\\"))
        {
            throw new IllegalArgumentException(
                    "非法的业务名称：" + biz
            );
        }

        if (source == null || source.isBlank()) {
            throw new IllegalArgumentException("文档 source 不能为空");
        }

        if(docs == null || docs.isEmpty()){
            throw new IllegalArgumentException("chunk 列表不能为空");
        }

        //2、确定当前业务的索引目录
        Path bizIndexPath = indexBasePath.resolve(biz);

        // 如果目录不存在，则创建
        Files.createDirectories(bizIndexPath);

        // 三、将 Spring AI 的 Document 转换成 Lucene 的 Document
        List<org.apache.lucene.document.Document> luceneDocs =
                new ArrayList<>();

        for (int i = 0; i < docs.size(); i++) {

            // 当前 chunk 是 Spring AI 的 Document
            Document chunk = docs.get(i);

            if (chunk == null
                    || chunk.getText() == null
                    || chunk.getText().isBlank()) {
                throw new IllegalArgumentException(
                        "第 " + i + " 个 chunk 的文本为空"
                );
            }

            // 新建一条 Lucene 索引记录
            org.apache.lucene.document.Document luceneDoc = new org.apache.lucene.document.Document();

            // source：文档来源
            // StringField 不进行分词，方便精确查找同一个 source
            luceneDoc.add(new StringField(
                    "source",
                    source,
                    Field.Store.YES
            ));

            //方便后期去重，让两者的chunkIndex一致
            Object indexValue = chunk.getMetadata().get("chunkIndex");

            if(!(indexValue instanceof Number)){
                throw new IllegalStateException(
                        "chunk 缺少有效的 chunkIndex，source=" + source
                );
            }

            // 将 Number 转成 int
            int chunkIndex = ((Number) indexValue).intValue();

            // chunk 在当前文档中的序号
            luceneDoc.add(new StoredField(
                    "chunkIndex",
                    chunkIndex
            ));

            // chunk 原文
            // TextField 会使用 CJKAnalyzer 分析并建立索引
            // Store.YES 表示后续搜索时可以取回原文
            luceneDoc.add(new TextField(
                    "text",
                    chunk.getText(),
                    Field.Store.YES
            ));

            luceneDocs.add(luceneDoc);
        }

        // 四、打开业务对应的索引目录，写入索引
        try (
                // 打开当前业务的 Lucene 索引目录
                Directory directory = FSDirectory.open(bizIndexPath);

                // 创建中文分析器
                CJKAnalyzer analyzer = new CJKAnalyzer();

                // 创建索引写入器
                IndexWriter writer = new IndexWriter(
                        directory,
                        new IndexWriterConfig(analyzer)
                )
        ){
            // 根据 source 替换该文档原来的所有 chunk 索引。
            // 如果原来没有这个 source，则添加新记录。
            writer.updateDocuments(
                    new Term("source", source),
                    luceneDocs
            );

            // 提交写入
            writer.commit();
        }
    }
}
