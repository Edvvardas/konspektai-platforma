package lt.vgtu.konspektai.material.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record MaterialDetailResponse(UUID id, String title, String description, String form, String formLabel,
                                     String status, String statusLabel, UUID topicId, UUID typeId, TopicPathResponse path,
                                     String typeName, String authorName, Instant publishedAt, long downloadCount,
                                     double ratingAvg, int ratingCount, Integer myScore, boolean mine,
                                     boolean rightsConfirmed, FileInfoResponse file, ContentResponse content,
                                     List<CommentResponse> comments, boolean canAdminRemove) {
}
