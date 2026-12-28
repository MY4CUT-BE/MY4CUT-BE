package com.my4cut.domain.media.repository;

import com.my4cut.domain.media.entity.MediaFile;
import com.my4cut.domain.media.enums.MediaType;
import com.my4cut.domain.user.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * MediaFile 엔티티에 대한 데이터 접근 기능을 제공하는 리포지토리 인터페이스.
 */
@Repository
public interface MediaFileRepository extends JpaRepository<MediaFile, Long> {
    @EntityGraph(attributePaths = {"mediaObject", "uploader"})
    List<MediaFile> findAllByWorkspaceIdAndMediaType(Long workspaceId, MediaType mediaType, Sort sort);

    @EntityGraph(attributePaths = "mediaObject")
    @Query("""
            select mediaFile from MediaFile mediaFile
            where mediaFile.uploader = :uploader
              and mediaFile.fileUrl not like concat(:excludedPrefix, '%')
            """)
    Page<MediaFile> findAllByUploaderExcludingFileUrlPrefix(
            @Param("uploader") User uploader,
            @Param("excludedPrefix") String excludedPrefix,
            Pageable pageable
    );

    boolean existsByWorkspaceIdAndIsFinalTrue(Long workspaceId);

    Optional<MediaFile> findTopByWorkspaceIdOrderByCreatedAtDesc(Long workspaceId);

    @Modifying(clearAutomatically = true)
    @Query("""
            update MediaFile mediaFile
            set mediaFile.isFinal = false
            where mediaFile.workspace.id = :workspaceId
              and mediaFile.mediaType = :mediaType
              and mediaFile.id <> :photoId
            """)
    void clearFinalPhotosExcept(
            @Param("workspaceId") Long workspaceId,
            @Param("mediaType") MediaType mediaType,
            @Param("photoId") Long photoId
    );

    long countByMediaObjectId(Long mediaObjectId);

    Optional<MediaFile> findTopByWorkspaceIdAndMediaTypeOrderByCreatedAtDesc(
            Long workspaceId,
            MediaType mediaType
    );
}
