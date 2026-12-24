
package ru.itpark.websocketchat.application.files.mapper

import org.mapstruct.Mapper
import org.mapstruct.Mapping
import ru.itpark.websocketchat.domain.files.FilesMetadata
import ru.itpark.websocketchat.presentation.files.dto.responses.UploadFileResponse

@Mapper(componentModel = "spring")
interface FilesMapper {

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "uploadStatus", constant = "UPLOADED")
    fun toFilesMetadata(
        uploadFileResponse: UploadFileResponse
    ): FilesMetadata
}
