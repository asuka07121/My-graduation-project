package com.learningqa.document;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class DocumentChunker {

    public enum Strategy { FIXED, PARAGRAPH, TOPIC }
    public record Settings(Strategy strategy, int size, int overlap) {
        public Settings {
            if (strategy == null || size < 1 || overlap < 0 || overlap >= size)
                throw new IllegalArgumentException("切分长度应为正数，重叠应在 0 到长度减一之间");
        }
    }
    public static final Settings BASELINE = new Settings(Strategy.FIXED, 240, 40);
    // 从清洗前的页文本计数，码点区间 [start, end)，不改变正式接口返回结构。
    public record Located(DocumentChunk chunk, int start, int end) {}
    private static final java.util.regex.Pattern HEADING = java.util.regex.Pattern.compile(
            "(?m)^[\\t ]*(?:#{1,6}\\s+|第[一二三四五六七八九十百0-9]+[章节]|[一二三四五六七八九十]+、|\\d+(?:\\.\\d+)*[、.． ]+)");

    public List<DocumentChunk> split(List<PdfTextExtractor.PdfPage> pages) {
        return split(pages, BASELINE).stream().map(Located::chunk).toList();
    }

    public List<Located> split(List<PdfTextExtractor.PdfPage> pages, Settings settings) {
        List<Located> chunks = new ArrayList<>();
        for (var page : pages) {
            String source = page.text();
            var headings = new java.util.HashSet<Integer>();
            if (settings.strategy() == Strategy.TOPIC) {
                var matcher = HEADING.matcher(source);
                while (matcher.find()) headings.add(matcher.start());
            }
            int[] raw = source.codePoints().toArray();
            int[] text = new int[raw.length];
            int[] positions = new int[raw.length];
            // 1 为句末，2 为换行，3 为小节标题。标题优先，跨页另起。
            int[] boundary = new int[raw.length + 1];
            int count = 0;
            for (int i = 0, offset = 0; i < raw.length; i++) {
                int c = raw[i];
                if (headings.contains(offset)) boundary[count] = 3;
                offset += Character.charCount(c);
                if (c == ' ' || c >= 9 && c <= 13) {
                    if (count == 0) continue;
                    if (text[count - 1] != ' ') {
                        positions[count] = i;
                        text[count++] = ' ';
                    }
                    if (c == '\n' || c == '\r') boundary[count] = 2;
                    continue;
                }
                if (count == 0 && Character.isWhitespace(c)) continue;
                positions[count] = i;
                text[count++] = c;
                if ("。！？!?；".indexOf(c) >= 0) boundary[count] = 1;
            }
            while (count > 0 && Character.isWhitespace(text[count - 1])) count--;
            int number = 1;
            for (int start = 0; start < count;) {
                int end = start + Math.min(count - start, settings.size());
                boolean topicEnd = false;
                if (settings.strategy() != Strategy.FIXED) {
                    int best = end, priority = 0;
                    for (int i = start + 1; i <= end; i++) {
                        if (boundary[i] == 3) {
                            best = i;
                            topicEnd = true;
                            break;
                        }
                        if (end < count && i - start > Math.max(settings.overlap(),settings.size()/2)
                                && boundary[i] >= priority && boundary[i] > 0) {
                            best = i;
                            priority = boundary[i];
                        }
                    }
                    end = best;
                }
                String content = new String(text, start, end - start);
                if (!content.isBlank()) chunks.add(new Located(
                        new DocumentChunk(page.pageNumber(), number++, content),
                        positions[start], positions[end - 1] + 1));
                if (end == count) break;
                start = topicEnd ? end : end - settings.overlap();
            }
        }
        return chunks;
    }

    public record DocumentChunk(
            int pageNumber, int chunkNumber, String text
    ) {}
}
