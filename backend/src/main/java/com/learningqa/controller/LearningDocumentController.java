package com.learningqa.controller;

import com.learningqa.document.DocumentChunker;
import com.learningqa.document.PdfTextExtractor;
import com.learningqa.entity.LearningDocument;
import com.learningqa.service.DocumentChunkPersistence;
import com.learningqa.service.DocumentDeletionService;
import com.learningqa.service.LearningDocumentService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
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
import java.security.Principal;

import java.util.List;
import org.springframework.web.bind.annotation.PathVariable;

@RestController
@RequestMapping({"/api/documents","/api/admin/documents"})
public class LearningDocumentController {

    private final DocumentDeletionService deletionService;
    private final LearningDocumentService documentService;
    private final DocumentChunkPersistence chunkPersistence;

    public LearningDocumentController(
            DocumentDeletionService deletionService,
            LearningDocumentService documentService,
            DocumentChunkPersistence chunkPersistence) {
        this.deletionService = deletionService;
        this.documentService = documentService;
        this.chunkPersistence = chunkPersistence;
    }

    static boolean admin(Principal user) {
        return user instanceof org.springframework.security.core.Authentication auth &&
                auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
    }

    static long owner(LearningDocumentService docs,Principal user,long id,boolean write) {
        Long uploader=docs.ownerOfPublic(id);
        if (uploader == null && !admin(user)) return Long.parseLong(user.getName());
        if (uploader != null && (admin(user) || !write)) return uploader;
        throw new ResponseStatusException(HttpStatus.NOT_FOUND,"资料不存在");
    }

    @GetMapping
    public List<LearningDocument> list(Principal user) {
        return documentService.listVisible(Long.parseLong(user.getName()), admin(user));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable("id") long id, Principal user) {
        deletionService.delete(owner(documentService,user,id,true), id);
    }

    @PostMapping(
            value = "/validate",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public UploadValidationResponse validateUpload(
            @RequestParam("file") MultipartFile file,
            @RequestParam("courseCode") String courseCode
    ) throws IOException {

        if (!documentService.activeCourse(courseCode)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "科目不存在或已停用"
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
    @org.springframework.transaction.annotation.Transactional
    public LearningDocument upload(
            Principal user,
            @RequestParam("file") MultipartFile file,
            @RequestParam("courseCode") String courseCode
    ) throws IOException {

        // 复用之前已经验证过的校验逻辑。
        validateUpload(file, courseCode);

        return documentService.saveValidated(Long.parseLong(user.getName()), file, courseCode, admin(user));
    }

    public record UploadValidationResponse(
            String originalName,
            String courseCode,
            long fileSize
    ) {}
    @GetMapping("/{id}/pages")
    public List<PdfTextExtractor.PdfPage> pages(@PathVariable("id") Long id, Principal user) {
        return documentService.readPages(owner(documentService,user,id,false), id);
    }

    @GetMapping("/{id}/chunks")
    public List<DocumentChunker.DocumentChunk> chunks(@PathVariable("id") Long id, Principal user) {
        return documentService.readChunks(owner(documentService,user,id,false), id);
    }

    @PostMapping("/{id}/chunks")
    public ChunkBuildResponse buildChunks(@PathVariable("id") Long id, Principal user) {
        long userId = owner(documentService,user,id,true);
        List<DocumentChunker.DocumentChunk> chunks = documentService.chunksForBuild(userId, id);

        chunkPersistence.replace(userId, id, chunks);
        return new ChunkBuildResponse(id, chunks.size());
    }

    public record ChunkBuildResponse(Long documentId, int chunkCount) {}
}
