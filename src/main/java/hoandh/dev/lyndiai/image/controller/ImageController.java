package hoandh.dev.lyndiai.image.controller;

import hoandh.dev.lyndiai.common.response.ApiResponse;
import hoandh.dev.lyndiai.image.service.ImageService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/v1/images")
@RequiredArgsConstructor
public class ImageController {

    private final ImageService imageService;

    @PostMapping(value = "/process", produces = MediaType.IMAGE_JPEG_VALUE)
    public ResponseEntity<byte[]> processImage(
            @RequestHeader("X-Client-Id") UUID clientId,
            @RequestParam("file") MultipartFile file,
            @RequestParam("prompt") String prompt
    ) {
        byte[] imageBytes = imageService.processImage(clientId, file, prompt);
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_JPEG)
                .body(imageBytes);
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<String>>> getPresignedUrls(
            @RequestHeader("X-Client-Id") UUID clientId
    ) {
        List<String> urls = imageService.getPresignedUrls(clientId);
        return ResponseEntity.ok(ApiResponse.success(urls));
    }
}
