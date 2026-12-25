package com.yxnp.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.yxnp.controller.AdminSupplyController;
import com.yxnp.dto.SupplyInfoResponse;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StreamUtils;

/**
 * 图片展示与管理员审核图片的静态及结构测试。
 *
 * 不启动 Spring Boot，不连接数据库，不进行浏览器渲染。
 */
class ProductImageDisplayTest {

    @Test
    void buyerAndFarmerImageStylesUseFourByThreeContainWithoutCropping() throws Exception {
        String buyer = readResource("static/css/buyer.css");
        assertThat(buyer).contains(".supply-image-wrap,", ".supply-detail-image",
                "aspect-ratio: 4 / 3;", "object-fit: contain;",
                "object-position: center;", "max-width: 420px;",
                "grid-template-columns: repeat(auto-fit, minmax(280px, 1fr));");
        assertThat(buyer).doesNotContain("object-fit: cover");
        assertThat(buyer).doesNotContain(".supply-image-wrap {\n    height: 170px;");

        String farmer = readResource("static/css/farmer.css");
        assertThat(farmer).contains(".supply-image-preview", "width: 240px;",
                "max-width: 100%;", "aspect-ratio: 4 / 3;",
                "object-fit: contain;", "object-position: center;");
        assertThat(farmer).doesNotContain("object-fit: cover");
    }

    @Test
    void adminSupplyImageStylesUseFixedThumbnailAndBoundedDetailImage() throws Exception {
        String admin = readResource("static/css/admin-business.css");
        assertThat(admin).contains(".supply-thumb-cell", "width: 96px;",
                ".admin-supply-thumb", "width: 80px;", "aspect-ratio: 4 / 3;",
                ".admin-supply-detail-image", "max-width: 360px;",
                "object-fit: contain;", "object-position: center;",
                ".admin-supply-image-placeholder");
        assertThat(admin).doesNotContain("object-fit: cover");
    }

    @Test
    void adminSupplyPageHasImageColumnDetailImageAndPreservedBusinessControls() throws Exception {
        String html = readResource("templates/admin/supplies.html");
        assertThat(html).contains("<th scope=\"col\">商品图片</th>",
                "id=\"admin-supply-detail-image\"", "class=\"admin-supply-detail-image\"",
                "id=\"supply-table-body\"", "id=\"supply-detail-dialog\"",
                "id=\"detail-product-name\"", "id=\"detail-farmer\"", "id=\"detail-category\"",
                "id=\"detail-price\"", "id=\"detail-stock\"", "id=\"detail-origin\"",
                "id=\"detail-audit-status\"", "id=\"detail-create-time\"",
                "id=\"detail-description\"", "id=\"detail-audit-remark\"",
                "id=\"audit-dialog\"", "id=\"audit-remark\"", "id=\"audit-submit-button\"");
        assertThat(html).contains("colspan=\"9\"", "<th scope=\"col\">操作</th>");
        assertThat(html).doesNotContain("innerHTML");
    }

    @Test
    void adminSupplyScriptReadsImageUrlAndCreatesSafeDomElementsWithFallback() throws Exception {
        String script = readResource("static/js/admin-supplies.js");
        assertThat(script).contains("detailImage: document.getElementById('admin-supply-detail-image')",
                "function renderSupplyImage(container, url, alt)",
                "renderSupplyImage(thumbnail, supply.imageUrl, displayName + ' 商品图片');",
                "renderSupplyImage(elements.detailImage, supply.imageUrl,",
                "document.createElement('img')", "image.src = url;", "image.alt = alt ||",
                "image.addEventListener('error'", "container.appendChild(imagePlaceholder());",
                "admin-supply-thumb", "admin-supply-detail-image",
                "暂无图片", "colSpan = 9");
        assertThat(script).doesNotContain("innerHTML", "eval(", "document.write");
    }

    @Test
    void sharedBuyerImageRendererKeepsPlaceholderOnMissingOrFailedImage() throws Exception {
        String common = readResource("static/js/buyer-common.js");
        assertThat(common).contains("function renderImage(container, url, alt)",
                "function supplyImage(url, alt)", "renderImage(wrapper, url, alt);",
                "function fillDetailImage(container, url, alt)",
                "renderImage(container, url, alt);",
                "container.textContent = '';", "暂无图片", "supply-image-placeholder",
                "image.addEventListener('error'");
        assertThat(common).doesNotContain("innerHTML", "eval(", "document.write");
        assertThat(count(common, "image.addEventListener('error'")).isEqualTo(1);
    }

    @Test
    void adminPendingSupplyResponseStillCarriesImageUrl() throws Exception {
        assertThat(SupplyInfoResponse.class.getMethod("getImageUrl").getReturnType())
                .isEqualTo(String.class);

        Method method = AdminSupplyController.class.getMethod("getPendingSupplies",
                com.yxnp.security.LoginUser.class, int.class, int.class);
        Type returnType = method.getGenericReturnType();
        assertThat(returnType).isInstanceOf(ParameterizedType.class);
        Type payloadType = ((ParameterizedType) returnType).getActualTypeArguments()[0];
        assertThat(((ParameterizedType) payloadType).getActualTypeArguments()[0])
                .isEqualTo(com.yxnp.dto.SupplyInfoPageResponse.class);

        String mapper = readResource("mapper/SupplyInfoMapper.xml");
        assertThat(mapper).contains("s.image_url AS imageUrl",
                "select id=\"selectPendingSupplies\"",
                "<include refid=\"SupplyInfoResponseColumns\"/>");
    }

    private int count(String text, String token) {
        int count = 0;
        int index = text.indexOf(token);
        while (index >= 0) {
            count++;
            index = text.indexOf(token, index + token.length());
        }
        return count;
    }

    private String readResource(String path) throws Exception {
        try (InputStream input = new ClassPathResource(path).getInputStream()) {
            return StreamUtils.copyToString(input, StandardCharsets.UTF_8);
        }
    }
}
