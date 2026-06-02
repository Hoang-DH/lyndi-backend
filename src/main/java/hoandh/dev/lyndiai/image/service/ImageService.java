package hoandh.dev.lyndiai.image.service;

import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

public interface ImageService {
    byte[] processImage(UUID clientId, MultipartFile file, String prompt);
    List<String> getPresignedUrls(UUID clientId);
}

