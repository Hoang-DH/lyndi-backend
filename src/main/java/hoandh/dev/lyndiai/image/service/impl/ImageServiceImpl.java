package hoandh.dev.lyndiai.image.service.impl;

import hoandh.dev.lyndiai.common.exception.AppException;
import hoandh.dev.lyndiai.config.MinioConfig;
import hoandh.dev.lyndiai.config.RestTemplateConfig;
import hoandh.dev.lyndiai.image.dto.ImageProcessResponse;
import hoandh.dev.lyndiai.image.mapper.ImageMapper;
import hoandh.dev.lyndiai.image.model.ImageMetadata;
import hoandh.dev.lyndiai.image.repository.ImageMetadataRepository;
import hoandh.dev.lyndiai.image.service.ImageService;
import io.minio.BucketExistsArgs;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.SetBucketPolicyArgs;
import io.minio.http.Method;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ImageServiceImpl implements ImageService {

    private final MinioClient minioClient;
    private final MinioConfig minioConfig;
    private final RestTemplate aiRestTemplate;
    private final RestTemplateConfig restTemplateConfig;
    private final ImageMetadataRepository repository;
    private final ImageMapper mapper;

    @Override
    @Transactional
    public byte[] processImage(UUID clientId, MultipartFile file, String prompt) {
        // Check rate limit: 2 requests per 24 hours
        Instant oneDayAgo = Instant.now().minus(24, ChronoUnit.HOURS);
        long processedCount = repository.countByClientIdAndCreatedAtAfter(clientId, oneDayAgo);
        if (processedCount >= 2) {
            throw new AppException(HttpStatus.PAYMENT_REQUIRED,
                    "Exceeded free credit limit of 2 image processing calls per day. Please subscribe to get more credits.");
        }

        if (file.isEmpty()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "File is empty");
        }

        // 1. Call external AI Service: POST /createImageGrok
        //    Headers: X-Client-Auth
        //    Form:    file, prompt
        byte[] processedImageBytes;
        String contentType = file.getContentType();
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.MULTIPART_FORM_DATA);
            headers.set("X-Client-Auth", restTemplateConfig.getAuthKey());

            ByteArrayResource fileResource = new ByteArrayResource(file.getBytes()) {
                @Override
                public String getFilename() {
                    return file.getOriginalFilename();
                }
            };

            MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
            body.add("file", fileResource);
            body.add("prompt", prompt);

            HttpEntity<MultiValueMap<String, Object>> requestEntity = new HttpEntity<>(body, headers);

            // The AI service returns JSON response containing image URLs, not raw bytes.
            // We fetch the response as a String because the server incorrectly returns Content-Type 'text/plain;charset=UTF-8',
            // which standard HttpMessageConverters fail to map to Map.class automatically.
            ResponseEntity<String> response = aiRestTemplate.postForEntity(
                    "/createImageGrok", requestEntity, String.class);
            String responseBody = response.getBody();
            if (responseBody == null) {
                throw new AppException(HttpStatus.INTERNAL_SERVER_ERROR, "AI service returned empty response");
            }

            com.fasterxml.jackson.databind.ObjectMapper objectMapper = new com.fasterxml.jackson.databind.ObjectMapper();
            Map<?, ?> responseMap = objectMapper.readValue(responseBody, Map.class);

            if (responseMap == null || !Boolean.TRUE.equals(responseMap.get("success"))) {
                throw new AppException(HttpStatus.INTERNAL_SERVER_ERROR, "AI service returned unsuccessful response");
            }

            Map<?, ?> dataMap = (Map<?, ?>) responseMap.get("data");
            if (dataMap == null) {
                throw new AppException(HttpStatus.INTERNAL_SERVER_ERROR, "AI service returned null data");
            }

            List<?> urls = (List<?>) dataMap.get("urls");
            if (urls == null || urls.isEmpty()) {
                throw new AppException(HttpStatus.INTERNAL_SERVER_ERROR, "AI service did not return any image URL");
            }

            String imageUrl = urls.get(0).toString();
            log.info("Downloading processed image from AI service URL: {}", imageUrl);

            // Download the actual image bytes from the temporary URL
            RestTemplate downloadRestTemplate = new RestTemplate();
            ResponseEntity<byte[]> downloadResponse = downloadRestTemplate.getForEntity(imageUrl, byte[].class);
            processedImageBytes = downloadResponse.getBody();

            if (processedImageBytes == null || processedImageBytes.length == 0) {
                throw new AppException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to download processed image from AI service");
            }

            MediaType responseContentType = downloadResponse.getHeaders().getContentType();
            if (responseContentType != null) {
                contentType = responseContentType.toString();
            }
            log.info("Successfully downloaded processed image: size={} bytes, contentType={}", processedImageBytes.length, contentType);
        } catch (AppException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Failed to call external AI service", ex);
            throw new AppException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to process image with AI: " + ex.getMessage());
        }

        // 2. Upload the processed image (returned by AI) to MinIO
        String processedFileName = "processed-" + file.getOriginalFilename();
        String objectKey = clientId.toString() + "/" + UUID.randomUUID() + "-" + processedFileName;

        try {
            boolean bucketExists = minioClient.bucketExists(
                    BucketExistsArgs.builder().bucket(minioConfig.getBucketName()).build()
            );
            if (!bucketExists) {
                minioClient.makeBucket(
                        MakeBucketArgs.builder().bucket(minioConfig.getBucketName()).build()
                );
                // Set bucket to public-read so clients can access images without auth
                String publicPolicy = String.format("""
                        {"Version":"2012-10-17","Statement":[{"Effect":"Allow","Principal":{"AWS":["*"]},"Action":["s3:GetObject"],"Resource":["arn:aws:s3:::%s/*"]}]}""",
                        minioConfig.getBucketName());
                minioClient.setBucketPolicy(
                        SetBucketPolicyArgs.builder()
                                .bucket(minioConfig.getBucketName())
                                .config(publicPolicy)
                                .build()
                );
            }

            try (java.io.ByteArrayInputStream bais = new java.io.ByteArrayInputStream(processedImageBytes)) {
                minioClient.putObject(
                        PutObjectArgs.builder()
                                .bucket(minioConfig.getBucketName())
                                .object(objectKey)
                                .stream(bais, processedImageBytes.length, -1)
                                .contentType(contentType)
                                .build()
                );
            }
            log.info("Uploaded processed image to MinIO: bucket={}, key={}", minioConfig.getBucketName(), objectKey);
        } catch (Exception ex) {
            log.error("Failed to upload processed image to MinIO", ex);
            throw new AppException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to store processed image: " + ex.getMessage());
        }

        // 3. Persist metadata in Postgres
        ImageMetadata metadata = new ImageMetadata();
        metadata.setClientId(clientId);
        metadata.setFileName(processedFileName);
        metadata.setBucketName(minioConfig.getBucketName());
        metadata.setFilePath(objectKey);
        metadata.setContentType(contentType);
        metadata.setFileSize((long) processedImageBytes.length);
        metadata.setAiResult(prompt);

        repository.save(metadata);
        return processedImageBytes;
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> getPresignedUrls(UUID clientId) {
        List<ImageMetadata> entities = repository.findByClientIdOrderByCreatedAtDesc(clientId);
        return entities.stream()
                .map(entity -> getPresignedUrl(entity.getBucketName(), entity.getFilePath()))
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    private String getPresignedUrl(String bucketName, String objectKey) {
        try {
            return minioClient.getPresignedObjectUrl(
                    GetPresignedObjectUrlArgs.builder()
                            .method(Method.GET)
                            .bucket(bucketName)
                            .object(objectKey)
                            .expiry(7 * 24 * 60 * 60) // 7 days
                            .build()
            );
        } catch (Exception e) {
            log.error("Failed to generate pre-signed URL for bucket={}, key={}", bucketName, objectKey, e);
            return null;
        }
    }
}
