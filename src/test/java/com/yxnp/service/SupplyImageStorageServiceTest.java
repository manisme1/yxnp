package com.yxnp.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.yxnp.exception.SupplyInfoBusinessException;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

/**
 * 图片本地存储服务的纯单元测试。所有写文件操作均发生在 JUnit 临时目录。
 */
class SupplyImageStorageServiceTest {

    private static final Pattern GENERATED_URL = Pattern.compile(
            "^/uploads/supply/[0-9a-f]{32}\\.(jpg|png)$");

    @TempDir
    Path tempDir;

    private SupplyImageStorageService service;

    @BeforeEach
    void setUp() {
        service = new SupplyImageStorageService(tempDir.toString());
    }

    @Test
    void storesJpegWithGeneratedNameUnderUploadRoot() throws Exception {
        byte[] bytes = imageBytes("jpg");
        String imageUrl = service.store(new MockMultipartFile(
                "file", "..\\..\\春天风景.JPG", "image/jpeg", bytes));

        assertThat(imageUrl).matches(GENERATED_URL);
        assertThat(imageUrl).endsWith(".jpg").doesNotContain("春天风景");
        Path stored = tempDir.resolve(imageUrl.substring("/uploads/".length())).normalize();
        assertThat(stored).startsWith(tempDir.resolve("supply").normalize());
        assertThat(Files.readAllBytes(stored)).isEqualTo(bytes);
    }

    @Test
    void storesPngAndNormalizesUppercaseExtension() throws Exception {
        byte[] bytes = imageBytes("png");
        String imageUrl = service.store(new MockMultipartFile(
                "file", "photo.PNG", "image/png", bytes));

        assertThat(imageUrl).matches(GENERATED_URL).endsWith(".png");
        Path stored = tempDir.resolve(imageUrl.substring("/uploads/".length())).normalize();
        assertThat(stored).exists();
        assertThat(Files.readAllBytes(stored)).isEqualTo(bytes);
    }

    @Test
    void rejectsEmptyFileWithoutCreatingUploadDirectoryFile() throws Exception {
        SupplyInfoBusinessException error = catchThrowableOfType(
                () -> service.store(new MockMultipartFile(
                        "file", "empty.jpg", "image/jpeg", new byte[0])),
                SupplyInfoBusinessException.class);

        assertThat(error).isNotNull();
        assertThat(error.getCode()).isEqualTo(SupplyInfoBusinessException.CODE_INVALID_REQUEST);
        assertThat(error.getMessage()).contains("请选择要上传的图片");
        assertThat(imagesInSupplyDirectory()).isEmpty();
    }

    @Test
    void rejectsUnsupportedFileExtension() throws Exception {
        SupplyInfoBusinessException error = catchThrowableOfType(
                () -> service.store(new MockMultipartFile(
                        "file", "animation.gif", "image/gif", imageBytes("png"))),
                SupplyInfoBusinessException.class);

        assertThat(error).isNotNull();
        assertThat(error.getMessage()).contains("仅支持 JPG、JPEG、PNG");
        assertThat(imagesInSupplyDirectory()).isEmpty();
    }

    @Test
    void rejectsTextFilePretendingToBeJpegEvenWhenContentTypeClaimsJpeg() throws Exception {
        SupplyInfoBusinessException error = catchThrowableOfType(
                () -> service.store(new MockMultipartFile(
                        "file", "fake.jpg", "image/jpeg",
                        "not an image".getBytes(java.nio.charset.StandardCharsets.UTF_8))),
                SupplyInfoBusinessException.class);

        assertThat(error).isNotNull();
        assertThat(error.getMessage()).contains("文件内容");
        assertThat(imagesInSupplyDirectory()).isEmpty();
    }

    @Test
    void rejectsPngContentWithJpegExtension() throws Exception {
        SupplyInfoBusinessException error = catchThrowableOfType(
                () -> service.store(new MockMultipartFile(
                        "file", "wrong.jpg", "image/jpeg", imageBytes("png"))),
                SupplyInfoBusinessException.class);

        assertThat(error).isNotNull();
        assertThat(error.getMessage()).contains("文件内容与图片扩展名不一致");
        assertThat(imagesInSupplyDirectory()).isEmpty();
    }

    @Test
    void rejectsFileLargerThanTwoMegabytes() throws Exception {
        byte[] oversized = new byte[(int) SupplyImageStorageService.MAX_FILE_SIZE + 1];
        SupplyInfoBusinessException error = catchThrowableOfType(
                () -> service.store(new MockMultipartFile(
                        "file", "large.jpg", "image/jpeg", oversized)),
                SupplyInfoBusinessException.class);

        assertThat(error).isNotNull();
        assertThat(error.getMessage()).contains("2MB");
        assertThat(imagesInSupplyDirectory()).isEmpty();
    }

    @Test
    void deletesOnlyGeneratedUrlAndLeavesInvalidPathsUntouched() throws Exception {
        String imageUrl = service.store(new MockMultipartFile(
                "file", "pear.jpeg", "image/jpeg", imageBytes("jpg")));
        Path stored = tempDir.resolve(imageUrl.substring("/uploads/".length())).normalize();
        assertThat(stored).exists();

        service.deleteGenerated(imageUrl);
        assertThat(stored).doesNotExist();

        SupplyInfoBusinessException traversal = catchThrowableOfType(
                () -> service.deleteGenerated("/uploads/supply/../outside.jpg"),
                SupplyInfoBusinessException.class);
        assertThat(traversal).isNotNull();
        assertThat(traversal.getMessage()).contains("路径不合法");
        SupplyInfoBusinessException arbitrary = catchThrowableOfType(
                () -> service.deleteGenerated("/images/supply/xuwen-pineapple.jpg"),
                SupplyInfoBusinessException.class);
        assertThat(arbitrary).isNotNull();
        assertThat(arbitrary.getMessage()).contains("路径不合法");
    }

    private List<Path> imagesInSupplyDirectory() throws Exception {
        Path supplyDirectory = tempDir.resolve("supply");
        if (!Files.exists(supplyDirectory)) {
            return java.util.Collections.emptyList();
        }
        try (Stream<Path> stream = Files.list(supplyDirectory)) {
            return stream.filter(Files::isRegularFile).collect(Collectors.toList());
        }
    }

    private byte[] imageBytes(String format) throws Exception {
        BufferedImage image = new BufferedImage(4, 3, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(new Color(47, 125, 74));
        graphics.fillRect(0, 0, 4, 3);
        graphics.dispose();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        if (!ImageIO.write(image, format, output)) {
            throw new IllegalStateException("No ImageIO writer for " + format);
        }
        return output.toByteArray();
    }
}
