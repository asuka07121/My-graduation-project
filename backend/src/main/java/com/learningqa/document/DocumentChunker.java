package com.learningqa.document;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class DocumentChunker {

    private static final int CHUNK_SIZE = 240;
    private static final int OVERLAP = 40;

    public List<DocumentChunk> split(
            List<PdfTextExtractor.PdfPage> pages) {
        List<DocumentChunk> chunks = new ArrayList<>();

        for (PdfTextExtractor.PdfPage page : pages) {
            String text = page.text().replaceAll("\\s+", " ").strip();
            int[] characters = text.codePoints().toArray();
            int chunkNumber = 1;

            for (int start = 0; start < characters.length;
                 start += CHUNK_SIZE - OVERLAP) {
                int end = Math.min(start + CHUNK_SIZE, characters.length);
                String content = new String(characters, start, end - start);

                chunks.add(new DocumentChunk(
                        page.pageNumber(), chunkNumber++, content
                ));

                if (end == characters.length) {
                    break;
                }
            }
        }

        return chunks;
    }

    public record DocumentChunk(
            int pageNumber, int chunkNumber, String text
    ) {}
}