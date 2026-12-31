package com.learningqa;

import com.learningqa.document.DocumentChunker;
import com.learningqa.service.DocumentChunkPersistence;
import com.learningqa.service.DocumentDeletionService;
import com.learningqa.entity.LearningDocument;
import com.learningqa.controller.LearningDocumentController;
import com.learningqa.mapper.LearningDocumentMapper;
import com.learningqa.service.LearningDocumentService;
import com.learningqa.document.PdfTextExtractor;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DocumentChunksTest {
    @Test
    void returnsChunksFromTheSavedPdfWithPageAndChunkNumbers() throws Exception {
        Path pdf = Path.of("../output/pdf/os-study-notes.pdf").toAbsolutePath().normalize();
        LearningDocument document = new LearningDocument();
        document.setId(17L);
        document.setStorageKey(pdf.getFileName().toString());
        LearningDocumentMapper mapper = mock(LearningDocumentMapper.class);
        when(mapper.findOwned(7L, 17L)).thenReturn(document);

        var service = new LearningDocumentService(
                mapper, pdf.getParent().toString(), new PdfTextExtractor(), new DocumentChunker(), "bge-m3");
        var mvc = MockMvcBuilders.standaloneSetup(new LearningDocumentController(
                mock(DocumentDeletionService.class), service, mock(DocumentChunkPersistence.class)))
                .build();

        var result = mvc.perform(get("/api/documents/17/chunks").principal(() -> "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].pageNumber").value(1))
                .andExpect(jsonPath("$[0].chunkNumber").value(1))
                .andExpect(jsonPath("$[0].text").value(containsString("进程与线程")))
                .andExpect(jsonPath("$[1].chunkNumber").value(2))
                .andReturn();
        System.out.println(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }
}
