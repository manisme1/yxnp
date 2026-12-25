package com.yxnp.web;

import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.yxnp.config.WebMvcConfig;
import com.yxnp.security.AuthInterceptor;
import com.yxnp.security.CsrfInterceptor;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 仅加载 MVC 资源映射的轻量测试，验证 /uploads/** 可以读取运行目录下的上传文件。
 */
class SupplyImageResourceAccessTest {

    private static String uploadDirectory;

    @TempDir
    Path tempDir;

    private AnnotationConfigWebApplicationContext context;

    @BeforeEach
    void setUp() {
        uploadDirectory = tempDir.toString();
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.register(ResourceOnlyConfig.class);
        context.refresh();
    }

    @AfterEach
    void tearDown() {
        if (context != null) {
            context.close();
        }
    }

    @Test
    void uploadedFileIsServedFromExternalUploadDirectoryAtUploadsUrl() throws Exception {
        Path supplyDir = Files.createDirectories(tempDir.resolve("supply"));
        byte[] imageBytes = "fake-png-for-resource-mapping-test"
                .getBytes(StandardCharsets.UTF_8);
        Files.write(supplyDir.resolve("sample.png"), imageBytes);

        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).build();
        mvc.perform(get("/uploads/supply/sample.png"))
                .andExpect(status().isOk())
                .andExpect(content().bytes(imageBytes));
        mvc.perform(get("/uploads/supply/not-found.png"))
                .andExpect(status().isNotFound());
    }

    @Configuration
    @EnableWebMvc
    static class ResourceOnlyConfig implements WebMvcConfigurer {

        @Override
        public void addResourceHandlers(ResourceHandlerRegistry registry) {
            new WebMvcConfig(mock(CsrfInterceptor.class), mock(AuthInterceptor.class),
                    uploadDirectory).addResourceHandlers(registry);
        }
    }
}
