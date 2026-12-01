package com.offerflow.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.offerflow.common.BusinessException;
import com.offerflow.entity.Attachment;
import com.offerflow.entity.Position;
import com.offerflow.mapper.AttachmentMapper;
import com.offerflow.mapper.PositionMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 岗位附件：招聘简章 PDF/DOCX 的存储、文本抽取与读取。
 * 抽取出的正文（extractedText）就是 W5 JD 建档的输入源之一：
 * 链接 / 粘贴文本 / 附件，三种 JD 来源统一归一成 jd_text。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AttachmentService {

    private static final Map<String, String> MIME = Map.of(
            "pdf", "application/pdf",
            "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document");

    private final AttachmentMapper attachmentMapper;
    private final PositionMapper positionMapper;

    @Value("${app.upload-dir:./uploads}")
    private String uploadDir;

    public Attachment upload(Long userId, Long positionId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(400, "文件为空");
        }
        Position pos = positionMapper.selectById(positionId);
        if (pos == null) {
            throw new BusinessException(404, "岗位不存在");
        }

        String original = sanitizeName(file.getOriginalFilename());
        String ext = extensionOf(original);
        if (!MIME.containsKey(ext)) {
            throw new BusinessException(400, "仅支持 pdf / docx 文件");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new BusinessException(500, "读取上传流失败");
        }

        // UUID 重命名落盘，杜绝路径穿越与重名覆盖
        String storedName = UUID.randomUUID().toString().replace("-", "") + "." + ext;
        Path dir = Paths.get(uploadDir, String.valueOf(userId)).toAbsolutePath().normalize();
        Path target = dir.resolve(storedName);
        try {
            Files.createDirectories(dir);
            Files.write(target, bytes);
        } catch (IOException e) {
            throw new BusinessException(500, "附件保存失败");
        }

        Attachment att = new Attachment();
        att.setPositionId(positionId);
        att.setUserId(userId);
        att.setFileName(original);
        att.setStoredPath(dir.getParent().relativize(target).toString().replace('\\', '/'));
        att.setMime(MIME.get(ext));
        att.setSize((long) bytes.length);
        att.setExtractedText(extract(ext, bytes));
        attachmentMapper.insert(att);
        return att;
    }

    /** 列表不携带正文，只回是否有抽取文本 + 文本长度 */
    public List<Map<String, Object>> listByPosition(Long positionId) {
        return attachmentMapper.selectList(
                        Wrappers.<Attachment>lambdaQuery()
                                .eq(Attachment::getPositionId, positionId)
                                .orderByDesc(Attachment::getId))
                .stream()
                .map(a -> Map.<String, Object>of(
                        "id", a.getId(),
                        "fileName", a.getFileName(),
                        "mime", a.getMime() == null ? "" : a.getMime(),
                        "size", a.getSize(),
                        "hasText", a.getExtractedText() != null,
                        "textLength", a.getExtractedText() == null ? 0 : a.getExtractedText().length(),
                        "createdAt", String.valueOf(a.getCreatedAt())))
                .toList();
    }

    /** 读取原始文件（校验上传者），返回 [attachment, bytes] */
    public Object[] raw(Long userId, Long attachmentId) {
        Attachment att = requireOwned(userId, attachmentId);
        Path path = Paths.get(uploadDir).toAbsolutePath().normalize().resolve(att.getStoredPath());
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(path);
        } catch (IOException e) {
            throw new BusinessException(404, "附件文件已丢失");
        }
        return new Object[]{att, bytes};
    }

    public String text(Long userId, Long attachmentId) {
        Attachment att = requireOwned(userId, attachmentId);
        return att.getExtractedText() == null ? "" : att.getExtractedText();
    }

    public void delete(Long userId, Long attachmentId) {
        Attachment att = requireOwned(userId, attachmentId);
        try {
            Files.deleteIfExists(Paths.get(uploadDir).toAbsolutePath().normalize().resolve(att.getStoredPath()));
        } catch (IOException e) {
            log.warn("删除磁盘附件失败: {}", att.getStoredPath(), e);
        }
        attachmentMapper.deleteById(attachmentId);
    }

    private Attachment requireOwned(Long userId, Long attachmentId) {
        Attachment att = attachmentMapper.selectById(attachmentId);
        if (att == null || !att.getUserId().equals(userId)) {
            throw new BusinessException(404, "附件不存在");
        }
        return att;
    }

    /** 抽取失败不阻断上传：扫描件/加密文档返回 null，降级为"仅存档" */
    private String extract(String ext, byte[] bytes) {
        try (InputStream in = new ByteArrayInputStream(bytes)) {
            String text = switch (ext) {
                case "pdf" -> extractPdf(in);
                case "docx" -> extractDocx(in);
                default -> null;
            };
            return text == null || text.isBlank() ? null : text.trim();
        } catch (Exception e) {
            log.info("附件文本抽取失败（降级为仅存档）: {}", e.getMessage());
            return null;
        }
    }

    private String extractPdf(InputStream in) throws IOException {
        try (PDDocument doc = PDDocument.load(in)) {
            if (doc.isEncrypted()) {
                throw new IOException("PDF 已加密");
            }
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            return stripper.getText(doc);
        }
    }

    private String extractDocx(InputStream in) throws IOException {
        try (XWPFDocument doc = new XWPFDocument(in);
             XWPFWordExtractor ex = new XWPFWordExtractor(doc)) {
            return ex.getText();
        }
    }

    private String sanitizeName(String name) {
        if (name == null || name.isBlank()) {
            return "unnamed";
        }
        // 只取文件名部分并剔除路径分隔符，防穿越
        String base = Paths.get(name).getFileName().toString();
        return base.replaceAll("[/\\\\]", "");
    }

    private String extensionOf(String name) {
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
