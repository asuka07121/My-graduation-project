package com.learningqa.document;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;

import java.util.List;
import org.springframework.web.bind.annotation.PathVariable;

@RestController
@RequestMapping("/api/documents")
public class LearningDocumentController {

    private final LearningDocumentMapper documentMapper;
    private final LearningDocumentService documentService;

    public LearningDocumentController(
            LearningDocumentMapper documentMapper,
            LearningDocumentService documentService) {
        this.documentMapper = documentMapper;
        this.documentService = documentService;
    }

    @GetMapping
    public List<LearningDocument> list() {
        return documentMapper.selectList(null);
    }
    @PostMapping(
            value = "/validate",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public UploadValidationResponse validateUpload(
            @RequestParam("file") MultipartFile file,
            @RequestParam("courseCode") String courseCode
    ) throws IOException {

        if (!Set.of("DS", "CO", "OS", "CN").contains(courseCode)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "科目代码无效"
            );
        }

        if (file.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "文件不能为空"
            );
        }

        // 初步检查 PDF 文件头，后续还要由 PDF 解析器验证内容。
        try (InputStream input = file.getInputStream()) {
            String header = new String(
                    input.readNBytes(5),
                    StandardCharsets.US_ASCII
            );

            if (!"%PDF-".equals(header)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "请上传 PDF 文件"
                );
            }
        }

        return new UploadValidationResponse(
                file.getOriginalFilename(),
                courseCode,
                file.getSize()
        );
    }

    @PostMapping(
            value = "/upload",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public LearningDocument upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam("courseCode") String courseCode
    ) throws IOException {

        // 复用之前已经验证过的校验逻辑。
        validateUpload(file, courseCode);

        return documentService.saveValidated(file, courseCode);
    }

    public record UploadValidationResponse(
            String originalName,
            String courseCode,
            long fileSize
    ) {}
    @GetMapping("/{id}/pages")
    public List<PdfTextExtractor.PdfPage> pages(@PathVariable("id") Long id) {
        return documentService.readPages(id);
    }

    @GetMapping("/{id}/chunks")
    public List<DocumentChunker.DocumentChunk> chunks(@PathVariable("id") Long id) {
        return documentService.readChunks(id);
    }
}
