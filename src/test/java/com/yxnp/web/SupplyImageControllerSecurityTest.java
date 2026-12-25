package com.yxnp.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yxnp.common.ApiResponse;
import com.yxnp.controller.SupplyImageController;
import com.yxnp.entity.SysUser;
import com.yxnp.exception.GlobalExceptionHandler;
import com.yxnp.mapper.SysUserMapper;
import com.yxnp.security.AuthInterceptor;
import com.yxnp.security.AuthSessionConstants;
import com.yxnp.security.CsrfInterceptor;
import com.yxnp.security.CsrfTokenManager;
import com.yxnp.service.SupplyImageStorageService;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.util.StreamUtils;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;

/**
 * 农户图片上传接口的纯 MockMvc 测试。
 *
 * 使用临时上传目录和 Mock 用户 Mapper，不加载 Spring Boot，不连接数据库。
 */
class SupplyImageControllerSecurityTest {

    @TempDir
    Path tempDir;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private CsrfTokenManager csrfTokenManager;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        SysUserMapper sysUserMapper = mock(SysUserMapper.class);
        when(sysUserMapper.selectCurrentUserById(1L)).thenReturn(user(1L, "admin01", 3, 1));
        when(sysUserMapper.selectCurrentUserById(2L)).thenReturn(user(2L, "farmer01", 1, 1));
        when(sysUserMapper.selectCurrentUserById(4L)).thenReturn(user(4L, "buyer01", 2, 1));

        csrfTokenManager = new CsrfTokenManager();
        ObjectMapper json = new ObjectMapper();
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new SupplyImageController(new SupplyImageStorageService(tempDir.toString())))
                .setControllerAdvice(new GlobalExceptionHandler())
                .addMappedInterceptors(new String[]{"/api/**"},
                        new CsrfInterceptor(csrfTokenManager, json),
                        new AuthInterceptor(sysUserMapper, json))
                .build();
    }

    @Test
    void farmerUploadsJpegAndReceivesGeneratedRelativeUrl() throws Exception {
        byte[] image = imageBytes("jpg");
        MockHttpSession session = sessionWithCsrf(2L);

        MvcResult result = mockMvc.perform(multipart("/api/farmer/supplies/image")
                        .file(jpegFile("..\\..\\orange.jpg", image))
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.imageUrl").isString())
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        String imageUrl = body.path("data").path("imageUrl").asText();
        assertThat(imageUrl).matches("^/uploads/supply/[0-9a-f]{32}\\.jpg$")
                .doesNotContain("orange");
        Path stored = storedPath(imageUrl);
        assertThat(stored).exists();
        assertThat(Files.readAllBytes(stored)).isEqualTo(image);
    }

    @Test
    void cleanupOnlyWorksFromTheUploadingSessionAndRemovesTheFile() throws Exception {
        MockHttpSession uploader = sessionWithCsrf(2L);
        String imageUrl = uploadJpeg(uploader);
        Path stored = storedPath(imageUrl);

        MockHttpSession anotherFarmerSession = sessionWithCsrf(2L);
        mockMvc.perform(delete("/api/farmer/supplies/image")
                        .param("imageUrl", imageUrl)
                        .session(anotherFarmerSession)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(anotherFarmerSession)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
        assertThat(stored).exists();

        mockMvc.perform(delete("/api/farmer/supplies/image")
                        .param("imageUrl", imageUrl)
                        .session(uploader)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(uploader)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
        assertThat(stored).doesNotExist();
    }

    @Test
    void rejectsEmptyUnsupportedSpoofedAndOversizedFilesThroughController() throws Exception {
        MockHttpSession session = sessionWithCsrf(2L);
        String token = csrfOf(session);

        assertRejected(session, token, new MockMultipartFile(
                "file", "empty.jpg", "image/jpeg", new byte[0]), "请选择");
        assertRejected(session, token, new MockMultipartFile(
                "file", "image.gif", "image/gif", imageBytes("png")), "仅支持");
        assertRejected(session, token, new MockMultipartFile(
                "file", "fake.jpg", "image/jpeg", "not an image".getBytes(StandardCharsets.UTF_8)),
                "文件内容");
        byte[] oversized = new byte[(int) SupplyImageStorageService.MAX_FILE_SIZE + 1];
        assertRejected(session, token, new MockMultipartFile(
                "file", "large.jpg", "image/jpeg", oversized), "2MB");
        assertThat(tempDir.resolve("supply")).doesNotExist();
    }

    @Test
    void anonymousBuyerAdminAndMissingCsrfCannotUpload() throws Exception {
        byte[] image = imageBytes("jpg");

        MockHttpSession anonymous = new MockHttpSession();
        csrfTokenManager.getOrCreateToken(anonymous);
        mockMvc.perform(multipart("/api/farmer/supplies/image")
                        .file(jpegFile("pear.jpg", image))
                        .session(anonymous)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(anonymous)))
                .andExpect(status().isUnauthorized());

        MockHttpSession buyer = sessionWithCsrf(4L);
        mockMvc.perform(multipart("/api/farmer/supplies/image")
                        .file(jpegFile("pear.jpg", image))
                        .session(buyer)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(buyer)))
                .andExpect(status().isForbidden());

        MockHttpSession admin = sessionWithCsrf(1L);
        mockMvc.perform(multipart("/api/farmer/supplies/image")
                        .file(jpegFile("pear.jpg", image))
                        .session(admin)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(admin)))
                .andExpect(status().isForbidden());

        MockHttpSession farmer = sessionWithCsrf(2L);
        mockMvc.perform(multipart("/api/farmer/supplies/image")
                        .file(jpegFile("pear.jpg", image))
                        .session(farmer))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        assertThat(tempDir.resolve("supply")).doesNotExist();
    }

    @Test
    void uploadExceptionsUseUnifiedFriendlyResponseFormat() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();

        ResponseEntity<ApiResponse<Void>> tooLarge = handler.handleUploadTooLarge(
                new MaxUploadSizeExceededException(2L * 1024L * 1024L + 1L));
        assertThat(tooLarge.getStatusCode()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE);
        assertThat(tooLarge.getBody()).isNotNull();
        assertThat(tooLarge.getBody().isSuccess()).isFalse();
        assertThat(tooLarge.getBody().getCode()).isEqualTo("IMAGE_TOO_LARGE");
        assertThat(tooLarge.getBody().getMessage()).contains("2MB");

        ResponseEntity<ApiResponse<Void>> malformed = handler.handleMultipartException(
                new MultipartException("multipart parse failure"));
        assertThat(malformed.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(malformed.getBody()).isNotNull();
        assertThat(malformed.getBody().isSuccess()).isFalse();
        assertThat(malformed.getBody().getMessage()).contains("图片上传请求格式错误");
    }

    @Test
    void commonRequestHelperSendsFormDataDirectlyWithoutJsonContentType() throws Exception {
        String common = readResource("static/js/common.js");
        assertThat(common).contains("typeof FormData !== 'undefined'",
                "options.body instanceof FormData",
                "fetchOptions.body = options.body;",
                "X-CSRF-Token");
        assertThat(common).doesNotContain("new FormData");
    }

    @Test
    void supplyFormScriptUploadsBeforeSavingAndBestEffortCleansFailedUpload() throws Exception {
        String script = readResource("static/js/farmer-supply-form.js");
        assertThat(script).contains("/api/farmer/supplies/image", "new FormData()",
                "formData.append('file', file)", "uploadSelectedImage(selectedFile)",
                "cleanupUploadedImage(uploadedUrl)", "'DELETE'", "2 * 1024 * 1024",
                "supply-image-file", "supply-image-preview");
        int uploadIndex = script.indexOf("uploadedUrl = await uploadSelectedImage(selectedFile)");
        int saveIndex = script.indexOf("await ui.requestJson(url, {");
        assertThat(uploadIndex).isGreaterThan(-1).isLessThan(saveIndex);
    }

    private void assertRejected(MockHttpSession session, String token,
                                MockMultipartFile file, String messagePart) throws Exception {
        mockMvc.perform(multipart("/api/farmer/supplies/image")
                        .file(file).session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString(messagePart)));
    }

    private String uploadJpeg(MockHttpSession session) throws Exception {
        MvcResult result = mockMvc.perform(multipart("/api/farmer/supplies/image")
                        .file(jpegFile("apple.jpg", imageBytes("jpg")))
                        .session(session)
                        .header(CsrfTokenManager.CSRF_HEADER, csrfOf(session)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .path("data").path("imageUrl").asText();
    }

    private MockMultipartFile jpegFile(String filename, byte[] bytes) {
        return new MockMultipartFile("file", filename, "image/jpeg", bytes);
    }

    private Path storedPath(String imageUrl) {
        return tempDir.resolve(imageUrl.substring("/uploads/".length())).normalize();
    }

    private MockHttpSession sessionWithCsrf(Long userId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(AuthSessionConstants.AUTH_USER_ID, userId);
        csrfTokenManager.getOrCreateToken(session);
        return session;
    }

    private String csrfOf(MockHttpSession session) {
        return (String) session.getAttribute(AuthSessionConstants.AUTH_CSRF_TOKEN);
    }

    private SysUser user(Long id, String username, int role, int status) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setUsername(username);
        user.setRealName(username);
        user.setRole(role);
        user.setStatus(status);
        return user;
    }

    private String readResource(String path) throws Exception {
        try (InputStream input = new ClassPathResource(path).getInputStream()) {
            return StreamUtils.copyToString(input, StandardCharsets.UTF_8);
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
