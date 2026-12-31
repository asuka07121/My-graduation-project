package com.learningqa.service;

import com.learningqa.document.DocumentChunker;
import com.learningqa.document.PdfTextExtractor;
import com.learningqa.entity.LearningDocument;
import com.learningqa.mapper.LearningDocumentMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.List;

@Service
public class LearningDocumentService {

    private final LearningDocumentMapper documentMapper;
    private final Path storageDirectory;
    private final PdfTextExtractor pdfTextExtractor;
    private final DocumentChunker documentChunker;
    private final String embeddingModel;

    public LearningDocumentService(
            LearningDocumentMapper documentMapper,
            @Value("${app.storage.directory}") String directory,
            PdfTextExtractor pdfTextExtractor,
            DocumentChunker documentChunker,
            @Value("${app.ollama.model}") String embeddingModel) {
        this.documentMapper = documentMapper;
        this.storageDirectory = Path.of(directory)
                .toAbsolutePath()
                .normalize();
        this.pdfTextExtractor = pdfTextExtractor;
        this.documentChunker = documentChunker;
        this.embeddingModel = embeddingModel;
    }

    public List<LearningDocument> listVisible(long userId, boolean admin) {
        return documentMapper.listVisible(userId, admin, embeddingModel);
    }

    // 公共文档保留上传者以兼容建库与删除事务。降级后的原上传者也不能修改公共文档。
    public Long ownerOfPublic(long id) {
        return documentMapper.publicOwner(id).orElse(null);
    }

    public boolean activeCourse(String code) {
        return code != null && code.equals(documentMapper.lockActiveCourse(code));
    }

    // 调用前必须完成文件和科目校验。
    public LearningDocument saveValidated(
            long userId, MultipartFile file, String courseCode, boolean shared) {

        String storageKey = UUID.randomUUID() + ".pdf";
        Path target = storageDirectory.resolve(storageKey);

        try {
            Files.createDirectories(storageDirectory);
        } catch (IOException e) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "无法创建资料目录", e
            );
        }

        try {
            // 使用系统生成的文件名，避免原始文件名造成覆盖或路径问题。
            try (InputStream input = file.getInputStream()) {
                Files.copy(input, target);
            }

            LearningDocument document = new LearningDocument();
            document.setUserId(userId);
            document.setShared(shared);
            document.setOriginalName(file.getOriginalFilename());
            document.setStorageKey(storageKey);
            document.setCourseCode(courseCode);
            document.setFileSize(file.getSize());
            document.setStatus("UPLOADED");
            document.setCreatedAt(LocalDateTime.now());

            if (documentMapper.insert(document) != 1) {
                throw new IllegalStateException("资料记录写入失败");
            }

            return document;
        } catch (IOException | RuntimeException e) {
            // 文件保存中断或数据库写入失败时，清理本次文件。
            try {
                Files.deleteIfExists(target);
            } catch (IOException cleanupError) {
                e.addSuppressed(cleanupError);
            }

            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "资料保存失败", e
            );
        }
    }
    public List<PdfTextExtractor.PdfPage> readPages(long userId, Long id) {
        LearningDocument document = documentMapper.findOwned(userId, id);
        if (document == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "资料不存在");
        }

        Path pdf = storageDirectory.resolve(document.getStorageKey()).normalize();
        if (!storageDirectory.equals(pdf.getParent()) || !Files.isRegularFile(pdf)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "资料文件不存在");
        }

        try {
            return pdfTextExtractor.extract(pdf);
        } catch (IOException e) {
            throw new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_ENTITY, "无法读取 PDF 内容", e
            );
        }
    }

    // 只有用户明确发起建库才记失败。预览只读，重建失败也不覆盖已有片段的状态。
    public List<DocumentChunker.DocumentChunk> chunksForBuild(long userId, Long id) {
        try {
            var chunks = readChunks(userId, id);
            if (chunks.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "PDF 没有可提取的文本");
            }
            return chunks;
        } catch (ResponseStatusException e) {
            if (e.getStatusCode().value() == 422) {
                documentMapper.markFailedIfEmpty(userId, id);
            }
            throw e;
        }
    }

    public List<DocumentChunker.DocumentChunk> readChunks(long userId, Long id) {
        return documentChunker.split(readPages(userId, id));
    }
}
