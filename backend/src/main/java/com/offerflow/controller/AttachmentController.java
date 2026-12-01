package com.offerflow.controller;

import com.offerflow.common.Result;
import com.offerflow.entity.Attachment;
import com.offerflow.security.UserContext;
import com.offerflow.service.AttachmentService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RestController
@RequiredArgsConstructor
public class AttachmentController {

    private final AttachmentService attachmentService;

    @PostMapping("/api/positions/{positionId}/attachments")
    public Result<Map<String, Object>> upload(@PathVariable Long positionId,
                                              @RequestParam("file") MultipartFile file) {
        Attachment att = attachmentService.upload(UserContext.currentUserId(), positionId, file);
        return Result.ok(Map.of(
                "id", att.getId(),
                "fileName", att.getFileName(),
                "hasText", att.getExtractedText() != null));
    }

    @GetMapping("/api/positions/{positionId}/attachments")
    public Result<List<Map<String, Object>>> list(@PathVariable Long positionId) {
        return Result.ok(attachmentService.listByPosition(positionId));
    }

    /** 原始文件流：inline=true 浏览器内预览（PDF），false 下载 */
    @GetMapping("/api/attachments/{id}/raw")
    public ResponseEntity<ByteArrayResource> raw(@PathVariable Long id,
                                                 @RequestParam(defaultValue = "true") boolean inline) {
        Object[] pair = attachmentService.raw(UserContext.currentUserId(), id);
        Attachment att = (Attachment) pair[0];
        byte[] bytes = (byte[]) pair[1];
        String encoded = URLEncoder.encode(att.getFileName(), StandardCharsets.UTF_8).replace("+", "%20");
        String disposition = (inline ? "inline" : "attachment") + "; filename*=UTF-8''" + encoded;
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(att.getMime()))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition)
                .body(new ByteArrayResource(bytes));
    }

    /** 抽取出的正文文本（W5 的 JD 建档接口会复用这份数据） */
    @GetMapping("/api/attachments/{id}/text")
    public Result<String> text(@PathVariable Long id) {
        return Result.ok(attachmentService.text(UserContext.currentUserId(), id));
    }

    @DeleteMapping("/api/attachments/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        attachmentService.delete(UserContext.currentUserId(), id);
        return Result.ok();
    }
}
