package com.yxnp.dto;

/**
 * 商品图片上传成功后返回的相对访问路径。
 */
public class SupplyImageUploadResponse {

    private final String imageUrl;

    public SupplyImageUploadResponse(String imageUrl) {
        this.imageUrl = imageUrl;
    }

    public String getImageUrl() {
        return imageUrl;
    }
}
