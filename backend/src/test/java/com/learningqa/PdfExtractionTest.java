package com.learningqa;

import com.learningqa.document.DocumentChunker;
import com.learningqa.document.PdfTextExtractor;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;

class PdfExtractionTest {

    @Test
    void shouldReadChineseTextFromFirstPage() throws IOException {
        Path pdf = Path.of(
                "D:/chatgpt/learning-qa/data/documents",
                "7a2c89ae-2257-4642-a02e-b1b2a3a8e175.pdf"
        );

        try (PDDocument document = Loader.loadPDF(pdf.toFile())) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setStartPage(1);
            stripper.setEndPage(1);

            String text = stripper.getText(document);
            System.out.println("第 1 页\n" + text);

            assertTrue(text.contains("循环等待"), "第 1 页应包含死锁笔记");
        }
    }
    @Test
    void shouldSplitPageAndKeepOverlap() {
        String text = "甲".repeat(200) + "乙".repeat(40) + "丙".repeat(10);

        var pages = java.util.List.of(
                new PdfTextExtractor.PdfPage(3, text)
        );
        var chunks = new DocumentChunker().split(pages);

        assertEquals(2, chunks.size());
        assertEquals(3, chunks.get(0).pageNumber());
        assertEquals(3, chunks.get(1).pageNumber());
        assertEquals(2, chunks.get(1).chunkNumber());
        assertEquals("甲".repeat(200) + "乙".repeat(40), chunks.get(0).text());
        assertEquals("乙".repeat(40) + "丙".repeat(10), chunks.get(1).text());
    }
}