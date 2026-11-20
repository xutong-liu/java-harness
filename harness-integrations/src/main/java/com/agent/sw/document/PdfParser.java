package com.agent.sw.document;

import org.apache.pdfbox.contentstream.PDFGraphicsStreamEngine;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.PDImage;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.apache.pdfbox.util.Matrix;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import technology.tabula.ObjectExtractor;
import technology.tabula.PageIterator;
import technology.tabula.RectangularTextContainer;
import technology.tabula.Table;
import technology.tabula.extractors.SpreadsheetExtractionAlgorithm;
import javax.imageio.ImageIO;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Component
public class PdfParser {

    public List<Piece> parse(Resource resource, String sourceName) {

        try (InputStream input = resource.getInputStream();
             PDDocument pdf = PDDocument.load(input)) {
            //用于存储数据以及数据所在的位置
            List<PdfBlock> blocks = new ArrayList<>();

            // 每一页分别收集文字和图片
            for (int pageIndex = 0; pageIndex < pdf.getNumberOfPages(); pageIndex++) {
                int pageNumber = pageIndex + 1;
                //获取这一页的pdf对象
                PDPage page = pdf.getPage(pageIndex);
                //提取当前页文字及其页面坐标，并放进 blocks
                collectText(pdf, pageNumber, blocks);

                ImageCollector imageCollector =
                        new ImageCollector(page, pageNumber, blocks);

                imageCollector.processPage(page);
            }

            // 表格提取器会按页返回表格及其位置
            collectTables(pdf, blocks);

            // 表格已经单独提取，移除落在表格区域里的重复文字
            removeTextInsideTables(blocks);

            // 按页、从上到下、从左到右排列
            blocks.sort(Comparator
                    .comparingInt(PdfBlock::pageNumber)
                    .thenComparingDouble(PdfBlock::top)
                    .thenComparingDouble(PdfBlock::left));

            List<Piece> result = toPiecesWithContext(blocks);

            System.out.printf("[PDF解析] source=%s 共 %d 个片段%n",
                    sourceName, result.size());

            return result;
        } catch (IOException e) {
            throw new RuntimeException("解析 PDF 失败：" + sourceName, e);
        }
    }
    /*
        * 根据页数提取文本数据，以及数据所在的坐标
        * @param 
        * @return
        * */
    private void collectText(
            PDDocument pdf,
            int pageNumber,
            List<PdfBlock> blocks
    ) throws IOException {
        PositionedTextStripper stripper =
                new PositionedTextStripper(pageNumber, blocks);

        stripper.setSortByPosition(true);
        stripper.setStartPage(pageNumber);
        stripper.setEndPage(pageNumber);
        stripper.getText(pdf);
    }

    private void collectTables(PDDocument pdf, List<PdfBlock> blocks)
            throws IOException {
        ObjectExtractor extractor = new ObjectExtractor(pdf);
        PageIterator pages = extractor.extract();
        SpreadsheetExtractionAlgorithm algorithm =
                new SpreadsheetExtractionAlgorithm();

        while (pages.hasNext()) {
            technology.tabula.Page page = pages.next();
            int pageNumber = page.getPageNumber();

            for (Table table : algorithm.extract(page)) {
                List<List<RectangularTextContainer>> rows = table.getRows();
                if (rows == null || rows.isEmpty()) {
                    continue;
                }

                String markdown = tableToMarkdown(rows);
                int rowCount = rows.size();
                int columnCount = rows.stream()
                        .mapToInt(List::size)
                        .max()
                        .orElse(0);

                blocks.add(new PdfBlock(
                        pageNumber,
                        table.getTop(),
                        table.getLeft(),
                        table.getBottom(),
                        table.getRight(),
                        BlockType.TABLE,
                        markdown,
                        null,
                        rowCount,
                        columnCount
                ));
            }
        }
    }

    private String tableToMarkdown(
            List<List<RectangularTextContainer>> rows
    ) {
        StringBuilder markdown = new StringBuilder();

        for (int rowIndex = 0; rowIndex < rows.size(); rowIndex++) {
            List<RectangularTextContainer> row = rows.get(rowIndex);
            markdown.append("|");

            for (RectangularTextContainer cell : row) {
                String text = cell.getText() == null
                        ? ""
                        : cell.getText().replace("\r", " ")
                                      .replace("|", "\\|")
                                      .trim();

                markdown.append(" ").append(text).append(" |");
            }

            markdown.append("\n");

            // 第一行作为表头
            if (rowIndex == 0) {
                markdown.append("|");
                for (int i = 0; i < row.size(); i++) {
                    markdown.append(" --- |");
                }
                markdown.append("\n");
            }
        }

        return markdown.toString();
    }

    private void removeTextInsideTables(List<PdfBlock> blocks) {
        List<PdfBlock> tables = blocks.stream()
                .filter(block -> block.type() == BlockType.TABLE)
                .toList();

        blocks.removeIf(block -> {
            if (block.type() != BlockType.TEXT) {
                return false;
            }

            double centerX = (block.left() + block.right()) / 2;
            double centerY = (block.top() + block.bottom()) / 2;

            return tables.stream().anyMatch(table ->
                    table.pageNumber() == block.pageNumber()
                            && centerX >= table.left()
                            && centerX <= table.right()
                            && centerY >= table.top()
                            && centerY <= table.bottom());
        });
    }

    private List<Piece> toPiecesWithContext(List<PdfBlock> blocks) {
        List<Piece> pieces = new ArrayList<>();

        for (int i = 0; i < blocks.size(); i++) {
            PdfBlock block = blocks.get(i);

            if (block.type() == BlockType.TEXT) {
                pieces.add(new Piece.Text(block.text()));
            } else if (block.type() == BlockType.TABLE) {
                String before = findNearbyText(blocks, i, -1);
                pieces.add(new Piece.Table(
                        block.text(),
                        before,
                        block.rows(),
                        block.columns()
                ));
            } else if (block.type() == BlockType.IMAGE) {
                String before = findNearbyText(blocks, i, -1);
                String after = findNearbyText(blocks, i, 1);

                pieces.add(new Piece.Image(
                        block.imageBytes(),
                        "png",
                        before,
                        after
                ));
            }
        }

        return pieces;
    }

    /**
     * direction=-1 找前面的文字；direction=1 找后面的文字。
     * 只在同一页寻找，并限制距离，避免拿到离图片/表格太远的文字。
     */
    private String findNearbyText(
            List<PdfBlock> blocks,
            int currentIndex,
            int direction
    ) {
        PdfBlock target = blocks.get(currentIndex);

        for (int i = currentIndex + direction;
             i >= 0 && i < blocks.size();
             i += direction) {

            PdfBlock candidate = blocks.get(i);

            if (candidate.pageNumber() != target.pageNumber()) {
                break;
            }

            if (candidate.type() != BlockType.TEXT) {
                continue;
            }

            if (direction < 0) {
                double gap = target.top() - candidate.bottom();
                if (gap >= 0 && gap <= 180) {
                    return candidate.text();
                }
            } else {
                double gap = candidate.top() - target.bottom();
                if (gap >= 0 && gap <= 180) {
                    return candidate.text();
                }
            }
        }

        return "";
    }

    private enum BlockType {
        TEXT, TABLE, IMAGE
    }

    private record PdfBlock(
            int pageNumber,//记录数据在哪一页
            float top,//记录数据距离顶部有多远
            float left,//记录数据距离左边有多远
            float bottom,//记录数据距离底部有多远
            float right,//记录数据距离右边有多远
            BlockType type,//表示这个数据是什么类型的
            String text,//保存文本数据
            byte[] imageBytes,//保存图片的二进制字节数据
            int rows,//表格行数
            int columns //表格列数
    ) {}

    /**
     * PDFTextStripper 默认按行回调文字。
     * 这里保留每一行的位置，后面用于和图片、表格排序及关联上下文。
     */
    private static class PositionedTextStripper extends PDFTextStripper {
        private final int pageNumber;
        private final List<PdfBlock> blocks;

        PositionedTextStripper(int pageNumber, List<PdfBlock> blocks)
                throws IOException {
            this.pageNumber = pageNumber;
            this.blocks = blocks;
        }

        @Override
        protected void writeString(
                String text,
                List<TextPosition> textPositions
        ) throws IOException {
            String cleanText = text == null ? "" : text.trim();
            if (cleanText.isEmpty() || textPositions == null
                    || textPositions.isEmpty()) {
                return;
            }

            float left = Float.MAX_VALUE;
            float top = Float.MAX_VALUE;
            float right = 0;
            float bottom = 0;

            for (TextPosition position : textPositions) {
                float x = position.getXDirAdj();
                float y = position.getYDirAdj();
                float width = position.getWidthDirAdj();
                float height = position.getHeightDir();

                left = Math.min(left, x);
                top = Math.min(top, y);
                right = Math.max(right, x + width);
                bottom = Math.max(bottom, y + height);
            }

            blocks.add(new PdfBlock(
                    pageNumber,
                    top,
                    left,
                    bottom,
                    right,
                    BlockType.TEXT,
                    cleanText,
                    null,
                    0,
                    0
            ));
        }
    }

    /**
     * 捕捉 PDF 绘制图片时的回调，同时记录图片所在页面位置。
     */
    private static class ImageCollector extends PDFGraphicsStreamEngine {
        private final int pageNumber;
        private final List<PdfBlock> blocks;
        private Point2D currentPoint = new Point2D.Float(0, 0);

        ImageCollector(
                PDPage page,
                int pageNumber,
                List<PdfBlock> blocks
        ) {
            super(page);
            this.pageNumber = pageNumber;
            this.blocks = blocks;
        }

        @Override
        public void drawImage(PDImage pdImage) throws IOException {
            BufferedImage image = pdImage.getImage();
            if (image == null) {
                return;
            }

            ByteArrayOutputStream output = new ByteArrayOutputStream();
            ImageIO.write(image, "png", output);

            Matrix matrix =
                    getGraphicsState().getCurrentTransformationMatrix();

            Point2D p1 = matrix.transformPoint(0, 0);
            Point2D p2 = matrix.transformPoint(1, 0);
            Point2D p3 = matrix.transformPoint(0, 1);
            Point2D p4 = matrix.transformPoint(1, 1);

            double minX = Math.min(Math.min(p1.getX(), p2.getX()),
                    Math.min(p3.getX(), p4.getX()));
            double maxX = Math.max(Math.max(p1.getX(), p2.getX()),
                    Math.max(p3.getX(), p4.getX()));
            double minY = Math.min(Math.min(p1.getY(), p2.getY()),
                    Math.min(p3.getY(), p4.getY()));
            double maxY = Math.max(Math.max(p1.getY(), p2.getY()),
                    Math.max(p3.getY(), p4.getY()));

            PDRectangle cropBox = getPage().getCropBox();
            float left = (float) (minX - cropBox.getLowerLeftX());
            float right = (float) (maxX - cropBox.getLowerLeftX());
            float top = (float) (cropBox.getUpperRightY() - maxY);
            float bottom = (float) (cropBox.getUpperRightY() - minY);

            blocks.add(new PdfBlock(
                    pageNumber,
                    top,
                    left,
                    bottom,
                    right,
                    BlockType.IMAGE,
                    null,
                    output.toByteArray(),
                    0,
                    0
            ));
        }

        @Override public void appendRectangle(
                Point2D p0, Point2D p1, Point2D p2, Point2D p3) {
            currentPoint = p0;
        }

        @Override public void clip(int windingRule) {}
        @Override public void moveTo(float x, float y) {
            currentPoint = new Point2D.Float(x, y);
        }
        @Override public void lineTo(float x, float y) {
            currentPoint = new Point2D.Float(x, y);
        }
        @Override public void curveTo(
                float x1, float y1, float x2, float y2, float x3, float y3) {
            currentPoint = new Point2D.Float(x3, y3);
        }
        @Override public Point2D getCurrentPoint() {
            return currentPoint;
        }
        @Override public void closePath() {}
        @Override public void endPath() {}
        @Override public void strokePath() {}
        @Override public void fillPath(int windingRule) {}
        @Override public void fillAndStrokePath(int windingRule) {}
        @Override public void shadingFill(COSName shadingName) {}
    }
}