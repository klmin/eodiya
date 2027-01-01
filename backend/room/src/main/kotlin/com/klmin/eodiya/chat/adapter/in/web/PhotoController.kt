package com.klmin.eodiya.chat.adapter.`in`.web

import com.klmin.eodiya.chat.application.port.`in`.ListPhotosQuery
import com.klmin.eodiya.chat.application.port.`in`.ReadMessagesUseCase
import com.klmin.eodiya.chat.application.port.`in`.SendPhotoCommand
import com.klmin.eodiya.chat.application.port.`in`.SendPhotoUseCase
import com.klmin.eodiya.chat.application.port.`in`.ViewPhotoUseCase
import com.klmin.eodiya.chat.domain.Photo
import com.klmin.eodiya.common.ratelimit.RateLimited
import com.klmin.eodiya.common.security.CurrentMemberId
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID
import io.swagger.v3.oas.annotations.parameters.RequestBody as ApiRequestBody

@RestController
@RequestMapping("/api/rooms/{roomId}")
class PhotoController(private val sendPhotoUseCase: SendPhotoUseCase, private val viewPhotoUseCase: ViewPhotoUseCase, private val readMessagesUseCase: ReadMessagesUseCase) {

    /** 본문은 JPEG 파일 그대로다. 찍은 곳 같은 딸린 정보는 서버가 지운다. requestId 는 메시지를 보낼 때와 같다. */
    @ApiRequestBody(required = true, content = [Content(mediaType = MediaType.IMAGE_JPEG_VALUE, schema = Schema(type = "string", format = "binary"))])
    @RateLimited("send-photo", limit = 20, periodSeconds = 60)
    @PostMapping("/photos", consumes = [MediaType.IMAGE_JPEG_VALUE])
    @ResponseStatus(HttpStatus.CREATED)
    fun sendPhoto(@CurrentMemberId memberId: UUID, @PathVariable roomId: UUID, @RequestParam requestId: UUID?, request: HttpServletRequest): MessageResponse {
        // 한도를 넘는 본문을 끝까지 메모리에 올리지 않는다
        val file = request.inputStream.readNBytes(Photo.MAX_BYTES + 1)
        return MessageResponse.from(sendPhotoUseCase.sendPhoto(SendPhotoCommand(roomId, memberId, file, requestId)))
    }

    /** 방의 사진을 최근 것부터. 볼 수 있는 것은 대화에서와 같다. 다음은 nextCursor 를 before 로 보낸다. */
    @GetMapping("/photos")
    fun listPhotos(@CurrentMemberId memberId: UUID, @PathVariable roomId: UUID, @RequestParam before: Long?): MessageListResponse = MessageListResponse.from(readMessagesUseCase.listPhotos(ListPhotosQuery(roomId, memberId, before)))

    // 볼 때마다 권한을 확인한다. 기본 헤더(no-store)대로 기기에 저장하지 않는다
    @GetMapping("/messages/{seq}/photo", produces = [MediaType.IMAGE_JPEG_VALUE])
    fun viewPhoto(@CurrentMemberId memberId: UUID, @PathVariable roomId: UUID, @PathVariable seq: Long): ResponseEntity<ByteArray> = ResponseEntity.ok()
        .contentType(MediaType.IMAGE_JPEG)
        .body(viewPhotoUseCase.viewPhoto(roomId, seq, memberId))
}
