package com.qilin.product.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ImageStorageServiceTest {

    @Test
    void detectsOnlySupportedImageMagicBytes() {
        byte[] jpeg = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0, 0, 0, 0, 0, 0, 0, 0, 0};
        byte[] png = new byte[]{(byte) 0x89, 'P', 'N', 'G', 0, 0, 0, 0, 0, 0, 0, 0};
        byte[] webp = new byte[]{'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P'};
        byte[] html = "<html><script>alert(1)</script>".getBytes();

        assertEquals(ImageStorageService.ImageType.JPEG, ImageStorageService.detect(jpeg));
        assertEquals(ImageStorageService.ImageType.PNG, ImageStorageService.detect(png));
        assertEquals(ImageStorageService.ImageType.WEBP, ImageStorageService.detect(webp));
        assertNull(ImageStorageService.detect(html));
    }
}
