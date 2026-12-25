package com.yxnp.controller;

import com.yxnp.common.ApiResponse;
import com.yxnp.dto.SupplyImageUploadResponse;
import com.yxnp.exception.SupplyInfoBusinessException;
import com.yxnp.security.RequireRole;
import com.yxnp.service.SupplyImageStorageService;
import java.util.HashSet;
import java.util.Set;
import javax.servlet.http.HttpSession;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 农户商品图片上传及未保存图片清理接口。
 */
@RestController
@RequestMapping("/api/farmer/supplies/image")
@RequireRole(1)
public class SupplyImageController {

    private static final String PENDING_UPLOAD_URLS =
            SupplyImageController.class.getName() + ".PENDING_UPLOAD_URLS";

    private final SupplyImageStorageService supplyImageStorageService;

    public SupplyImageController(SupplyImageStorageService supplyImageStorageService) {
        this.supplyImageStorageService = supplyImageStorageService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<SupplyImageUploadResponse>> upload(
            @RequestParam("file") MultipartFile file, HttpSession session) {
        String imageUrl = supplyImageStorageService.store(file);
        pendingUrls(session).add(imageUrl);
        return ResponseEntity.ok(ApiResponse.ok("图片上传成功",
                new SupplyImageUploadResponse(imageUrl)));
    }

    @DeleteMapping
    public ResponseEntity<ApiResponse<Void>> cleanup(
            @RequestParam("imageUrl") String imageUrl, HttpSession session) {
        Set<String> pending = pendingUrls(session);
        if (imageUrl == null || !pending.remove(imageUrl)) {
            throw SupplyInfoBusinessException.invalidRequest("只能清理本次上传的图片");
        }
        supplyImageStorageService.deleteGenerated(imageUrl);
        return ResponseEntity.ok(ApiResponse.ok("图片已清理", null));
    }

    @SuppressWarnings("unchecked")
    private Set<String> pendingUrls(HttpSession session) {
        Object current = session.getAttribute(PENDING_UPLOAD_URLS);
        if (current instanceof Set) {
            return (Set<String>) current;
        }
        Set<String> created = new HashSet<String>();
        session.setAttribute(PENDING_UPLOAD_URLS, created);
        return created;
    }
}
