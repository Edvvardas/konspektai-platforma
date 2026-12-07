package lt.vgtu.konspektai.material.controller;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import lt.vgtu.konspektai.material.domain.FileDownload;
import lt.vgtu.konspektai.material.dto.BodyRequest;
import lt.vgtu.konspektai.material.dto.MaterialDetailResponse;
import lt.vgtu.konspektai.material.dto.MaterialDtoMapper;
import lt.vgtu.konspektai.material.dto.MetadataRequest;
import lt.vgtu.konspektai.material.dto.MineResponse;
import lt.vgtu.konspektai.material.dto.ScoreRequest;
import lt.vgtu.konspektai.material.dto.SearchParams;
import lt.vgtu.konspektai.material.dto.SearchResponse;
import lt.vgtu.konspektai.material.dto.UploadResponse;
import lt.vgtu.konspektai.material.service.MaterialService;
import lt.vgtu.konspektai.shared.UserPrincipal;
import lt.vgtu.konspektai.shared.dto.MessageResponse;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Medžiagos paieška, įkėlimas, peržiūra, vertinimas ir komentavimas (PA3–PA6). */
@RestController
@RequiredArgsConstructor
public class MaterialApiController {

    private final MaterialService materialService;
    private final MaterialDtoMapper mapper;

    @GetMapping("/api/materials")
    public SearchResponse search(@ModelAttribute SearchParams params) {
        return mapper.toResponse(materialService.search(mapper.toCriteria(params)));
    }

    @PostMapping("/api/materials")
    public UploadResponse upload(@AuthenticationPrincipal UserPrincipal me, @ModelAttribute MetadataRequest form,
                                 @RequestParam(value = "file", required = false) MultipartFile file) {
        return mapper.toResponse(materialService.upload(me.id(), mapper.toMetadata(form), file));
    }

    @GetMapping("/api/materials/mine")
    public List<MineResponse> mine(@AuthenticationPrincipal UserPrincipal me) {
        return mapper.toMineResponses(materialService.byAuthor(me.id(), null));
    }

    @GetMapping("/api/materials/{id}")
    public MaterialDetailResponse details(@AuthenticationPrincipal UserPrincipal me, @PathVariable UUID id) {
        return mapper.toResponse(materialService.details(id, me));
    }

    @GetMapping("/api/materials/{id}/file")
    public ResponseEntity<Resource> file(@AuthenticationPrincipal UserPrincipal me, @PathVariable UUID id,
                                         @RequestParam(defaultValue = "false") boolean inline) {
        FileDownload download = materialService.download(id, me);
        ContentDisposition disposition = (inline ? ContentDisposition.inline() : ContentDisposition.attachment())
                .filename(download.fileName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .contentType(MediaType.parseMediaType(download.mimeType()))
                .contentLength(download.size())
                .body(new FileSystemResource(download.path()));
    }

    @PutMapping("/api/materials/{id}")
    public MessageResponse update(@AuthenticationPrincipal UserPrincipal me, @PathVariable UUID id,
                                  @RequestBody MetadataRequest form) {
        materialService.updateMetadata(id, me.id(), mapper.toMetadata(form));
        return new MessageResponse("Medžiagos informacija atnaujinta.");
    }

    @DeleteMapping("/api/materials/{id}")
    public MessageResponse delete(@AuthenticationPrincipal UserPrincipal me, @PathVariable UUID id) {
        materialService.delete(id, me.id());
        return new MessageResponse("Medžiaga pašalinta.");
    }

    @DeleteMapping("/api/admin/materials/{id}")
    public MessageResponse adminRemove(@AuthenticationPrincipal UserPrincipal me, @PathVariable UUID id) {
        materialService.removeByAdmin(id, me);
        return new MessageResponse("Medžiaga pašalinta.");
    }

    @PutMapping("/api/materials/{id}/rating")
    public MessageResponse rate(@AuthenticationPrincipal UserPrincipal me, @PathVariable UUID id,
                                @RequestBody ScoreRequest body) {
        materialService.rate(id, me.id(), body.score());
        return new MessageResponse("Įvertinimas išsaugotas.");
    }

    @PostMapping("/api/materials/{id}/comments")
    public MessageResponse comment(@AuthenticationPrincipal UserPrincipal me, @PathVariable UUID id,
                                   @RequestBody BodyRequest body) {
        materialService.addComment(id, me.id(), body.body() == null ? "" : body.body());
        return new MessageResponse("Komentaras paskelbtas.");
    }

    @PutMapping("/api/comments/{commentId}")
    public MessageResponse editComment(@AuthenticationPrincipal UserPrincipal me, @PathVariable UUID commentId,
                                       @RequestBody BodyRequest body) {
        materialService.editComment(commentId, me.id(), body.body() == null ? "" : body.body());
        return new MessageResponse("Komentaras atnaujintas.");
    }

    @DeleteMapping("/api/comments/{commentId}")
    public MessageResponse deleteComment(@AuthenticationPrincipal UserPrincipal me, @PathVariable UUID commentId) {
        materialService.deleteComment(commentId, me);
        return new MessageResponse("Komentaras pašalintas.");
    }
}
