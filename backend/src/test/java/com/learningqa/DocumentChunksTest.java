package com.learningqa;

import com.learningqa.document.DocumentChunker;
import com.learningqa.document.LearningDocument;
import com.learningqa.document.LearningDocumentController;
import com.learningqa.document.LearningDocumentMapper;
import com.learningqa.document.LearningDocumentService;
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
        when(mapper.selectById(17L)).thenReturn(document);

        var service = new LearningDocumentService(
                mapper, pdf.getParent().toString(), new PdfTextExtractor(), new DocumentChunker());
        var mvc = MockMvcBuilders.standaloneSetup(new LearningDocumentController(mapper, service))
                .build();

        var result = mvc.perform(get("/api/documents/17/chunks"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].pageNumber").value(1))
                .andExpect(jsonPath("$[0].chunkNumber").value(1))
                .andExpect(jsonPath("$[0].text").value(containsString("进程与线程")))
                .andExpect(jsonPath("$[1].chunkNumber").value(2))
                .andReturn();
        System.out.println(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }
}
