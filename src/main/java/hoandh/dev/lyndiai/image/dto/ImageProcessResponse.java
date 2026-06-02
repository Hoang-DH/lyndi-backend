package hoandh.dev.lyndiai.image.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ImageProcessResponse {
    private UUID id;
    private UUID clientId;
    private String fileName;
    private String filePath;
    private String contentType;
    private Long fileSize;
    private String aiResult;
    private String url;
    private Instant createdAt;
    private Instant updatedAt;
}
