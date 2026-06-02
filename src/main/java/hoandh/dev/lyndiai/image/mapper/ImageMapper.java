package hoandh.dev.lyndiai.image.mapper;

import hoandh.dev.lyndiai.image.dto.ImageProcessResponse;
import hoandh.dev.lyndiai.image.model.ImageMetadata;
import org.mapstruct.Mapper;
import org.mapstruct.factory.Mappers;

import java.util.List;

@Mapper(componentModel = "spring")
public interface ImageMapper {
    ImageMapper INSTANCE = Mappers.getMapper(ImageMapper.class);

    @org.mapstruct.Mapping(target = "url", ignore = true)
    ImageProcessResponse toResponse(ImageMetadata entity);
    List<ImageProcessResponse> toResponseList(List<ImageMetadata> entities);
}
