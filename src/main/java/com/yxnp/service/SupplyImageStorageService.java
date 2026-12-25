package com.yxnp.service;

import com.yxnp.exception.SupplyInfoBusinessException;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * 农户商品图片的本地存储服务。
 * 只接受真实的 JPG/JPEG/PNG 内容，保存名为服务端生成的随机文件名。
 */
@Service
public class SupplyImageStorageService {

    public static final long MAX_FILE_SIZE = 2L * 1024L * 1024L;

    private static final Pattern GENERATED_URL = Pattern.compile(
            "^/uploads/supply/[0-9a-f]{32}\\.(jpg|png)$");

    private static final byte[] PNG_SIGNATURE = {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    };

    private final Path uploadRoot;

    private final Path supplyDirectory;

    public SupplyImageStorageService(
            @Value("${yxnp.upload.dir:uploads}") String uploadDirectory) {
        String configured = uploadDirectory == null || uploadDirectory.trim().isEmpty()
                ? "uploads" : uploadDirectory.trim();
        this.uploadRoot = Paths.get(configured).toAbsolutePath().normalize();
        this.supplyDirectory = this.uploadRoot.resolve("supply").normalize();
    }

    public String store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw SupplyInfoBusinessException.invalidRequest("请选择要上传的图片");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw SupplyInfoBusinessException.invalidRequest("图片大小不能超过 2MB");
        }
        String extension = extensionOf(file.getOriginalFilename());
        String mediaType;
        if ("jpg".equals(extension) || "jpeg".equals(extension)) {
            mediaType = "jpg";
        } else if ("png".equals(extension)) {
            mediaType = "png";
        } else {
            throw SupplyInfoBusinessException.invalidRequest("仅支持 JPG、JPEG、PNG 格式的图片");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw SupplyInfoBusinessException.invalidRequest("图片读取失败，请重新选择文件");
        }
        if (bytes.length == 0 || bytes.length > MAX_FILE_SIZE) {
            throw SupplyInfoBusinessException.invalidRequest(
                    bytes.length == 0 ? "请选择要上传的图片" : "图片大小不能超过 2MB");
        }
        if (!signatureMatches(mediaType, bytes)) {
            throw SupplyInfoBusinessException.invalidRequest(
                    "文件内容与图片扩展名不一致，或不是有效的 JPG/PNG 图片");
        }
        BufferedImage decoded;
        try {
            decoded = ImageIO.read(new ByteArrayInputStream(bytes));
        } catch (IOException ex) {
            decoded = null;
        }
        if (decoded == null) {
            throw SupplyInfoBusinessException.invalidRequest("文件内容不是有效的 JPG 或 PNG 图片");
        }

        String filename = UUID.randomUUID().toString().replace("-", "") + "." + mediaType;
        Path target = supplyDirectory.resolve(filename).normalize();
        if (!target.startsWith(supplyDirectory)) {
            throw SupplyInfoBusinessException.invalidRequest("图片文件名不合法");
        }
        try {
            Files.createDirectories(supplyDirectory);
            Files.write(target, bytes, StandardOpenOption.CREATE_NEW);
        } catch (IOException ex) {
            throw SupplyInfoBusinessException.imageStorageFailed();
        }
        return "/uploads/supply/" + filename;
    }

    /**
     * 仅允许删除本项目上传接口生成格式的图片文件。
     */
    public void deleteGenerated(String imageUrl) {
        if (imageUrl == null || !GENERATED_URL.matcher(imageUrl).matches()) {
            throw SupplyInfoBusinessException.invalidRequest("待清理的图片路径不合法");
        }
        String filename = imageUrl.substring("/uploads/supply/".length());
        Path target = supplyDirectory.resolve(filename).normalize();
        if (!target.startsWith(supplyDirectory)) {
            throw SupplyInfoBusinessException.invalidRequest("待清理的图片路径不合法");
        }
        try {
            Files.deleteIfExists(target);
        } catch (IOException ex) {
            throw SupplyInfoBusinessException.imageStorageFailed();
        }
    }

    private String extensionOf(String originalFilename) {
        if (originalFilename == null) {
            return "";
        }
        int slash = Math.max(originalFilename.lastIndexOf('/'), originalFilename.lastIndexOf('\\'));
        int dot = originalFilename.lastIndexOf('.');
        if (dot <= slash || dot == originalFilename.length() - 1) {
            return "";
        }
        return originalFilename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private boolean signatureMatches(String mediaType, byte[] bytes) {
        if ("jpg".equals(mediaType)) {
            return bytes.length >= 3
                    && (bytes[0] & 0xFF) == 0xFF
                    && (bytes[1] & 0xFF) == 0xD8
                    && (bytes[2] & 0xFF) == 0xFF;
        }
        if (bytes.length < PNG_SIGNATURE.length) {
            return false;
        }
        for (int i = 0; i < PNG_SIGNATURE.length; i++) {
            if (bytes[i] != PNG_SIGNATURE[i]) {
                return false;
            }
        }
        return true;
    }
}
