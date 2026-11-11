package com.qilin.user.service;

import com.qilin.common.exception.BizException;
import io.minio.BucketExistsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.util.UUID;

@Service
public class AvatarStorageService {

    private static final long MAX_SIZE = 2 * 1024 * 1024;

    private final String endpoint;
    private final String publicEndpoint;
    private final String accessKey;
    private final String secretKey;
    private final String bucket;

    public AvatarStorageService(@Value("${qilin.minio.endpoint:}") String endpoint,
                                @Value("${qilin.minio.public-endpoint:}") String publicEndpoint,
                                @Value("${qilin.minio.access-key:}") String accessKey,
                                @Value("${qilin.minio.secret-key:}") String secretKey,
                                @Value("${qilin.minio.bucket:qilin-shop}") String bucket) {
        this.endpoint = endpoint;
        this.publicEndpoint = publicEndpoint;
        this.accessKey = accessKey;
        this.secretKey = secretKey;
        this.bucket = bucket;
    }

    public String storeAvatar(Long userId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BizException(400, "请选择头像图片");
        }
        if (file.getSize() > MAX_SIZE) {
            throw new BizException(400, "头像大小不能超过 2MB");
        }
        if (endpoint.isBlank() || accessKey.isBlank() || secretKey.isBlank()) {
            throw new BizException(503, "MinIO 尚未配置，无法上传头像");
        }
        try {
            byte[] bytes = file.getBytes();
            ImageType type = detect(bytes);
            if (type == null) {
                throw new BizException(400, "仅支持真实的 JPEG、PNG 或 WebP 图片");
            }
            MinioClient client = MinioClient.builder()
                    .endpoint(endpoint)
                    .credentials(accessKey, secretKey)
                    .build();
            if (!client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
                client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
            }
            String objectName = "avatars/" + userId + "/" + UUID.randomUUID() + "." + type.extension;
            client.putObject(PutObjectArgs.builder()
                    .bucket(bucket)
                    .object(objectName)
                    .contentType(type.contentType)
                    .stream(new ByteArrayInputStream(bytes), bytes.length, -1)
                    .build());
            return trimSlash(publicEndpoint) + "/" + bucket + "/" + objectName;
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException(502, "头像上传失败，请稍后重试");
        }
    }

    static ImageType detect(byte[] bytes) {
        if (bytes == null || bytes.length < 12) {
            return null;
        }
        if ((bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8
                && (bytes[2] & 0xFF) == 0xFF) {
            return ImageType.JPEG;
        }
        if ((bytes[0] & 0xFF) == 0x89 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G') {
            return ImageType.PNG;
        }
        if (bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return ImageType.WEBP;
        }
        return null;
    }

    private String trimSlash(String value) {
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }

    enum ImageType {
        JPEG("jpg", "image/jpeg"),
        PNG("png", "image/png"),
        WEBP("webp", "image/webp");

        private final String extension;
        private final String contentType;

        ImageType(String extension, String contentType) {
            this.extension = extension;
            this.contentType = contentType;
        }
    }
}
