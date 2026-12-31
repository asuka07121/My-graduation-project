package com.learningqa;

import com.learningqa.document.DocumentChunker;
import com.learningqa.document.DocumentChunker.*;
import com.learningqa.document.PdfTextExtractor.PdfPage;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class ChunkStrategiesTest {
    private final DocumentChunker chunker = new DocumentChunker();
    @Test void sourceOffsetsAndBoundaries() {
        var page = new PdfPage(3, "  📘  笔记\n一、进程\n进程共享资源。\n二、分页\n页表。");
        var input = List.of(page);
        var topics = chunker.split(input, new Settings(Strategy.TOPIC,240,40));
        assertEquals(3,topics.size());
        assertEquals("二、分页 页表。", topics.get(2).chunk().text());
        assertEquals(2,topics.get(0).start());
        assertEquals(3,topics.get(1).chunk().pageNumber());
        var raw = page.text().codePoints().toArray();
        for (var item : topics)
            assertEquals(item.chunk().text(),new String(raw,item.start(),item.end()-item.start()).replaceAll("\\s+"," "));
        assertEquals("📘 笔记 一、进程 进程共享资源。 二、分页 页表。",chunker.split(input).get(0).text());
    }
    @Test void paragraphBoundariesAndLimits() {
        var sample = List.of(new PdfPage(1, "第一段有六字\n下一段落有更多字。"));
        assertEquals("第一段有六字 ",chunker.split(sample,new Settings(Strategy.PARAGRAPH,10,0)).get(0).chunk().text());
        assertThrows(IllegalArgumentException.class,()->new Settings(Strategy.FIXED,4,4));
        assertThrows(IllegalArgumentException.class,()->new Settings(Strategy.FIXED,4,-1));
        for (var strategy : Strategy.values()) {
            var pieces = chunker.split(sample,new Settings(strategy,3,2));
            assertTrue(pieces.size()<20);
            assertTrue(pieces.stream().allMatch(p->p.chunk().text().length()<=3));
        }
    }
}
