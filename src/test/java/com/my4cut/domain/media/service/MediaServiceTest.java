package com.my4cut.domain.media.service;

import com.my4cut.domain.image.config.TutorialImageProperties;
import com.my4cut.domain.image.service.ImageStorageService;
import com.my4cut.domain.media.entity.MediaFile;
import com.my4cut.domain.media.entity.MediaObject;
import com.my4cut.domain.media.enums.MediaType;
import com.my4cut.domain.media.repository.MediaFileRepository;
import com.my4cut.domain.user.entity.User;
import com.my4cut.domain.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.tuple;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class MediaServiceTest {

    @Mock
    private MediaFileRepository mediaFileRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private ImageStorageService imageStorageService;

    @Mock
    private MediaFileLifecycleService mediaFileLifecycleService;

    @Mock
    private TutorialImageProperties tutorialImageProperties;

    @InjectMocks
    private MediaService mediaService;

    @Test
    void listUsesPhotoPreviewButDetailAndFallbacksUseOriginal() {
        User user = User.builder().nickname("owner").build();
        ReflectionTestUtils.setField(user, "id", 1L);
        MediaFile photo = media(user, 10L, MediaType.PHOTO, "original.jpg", "preview.webp");
        MediaFile legacy = media(user, 11L, MediaType.PHOTO, "legacy.jpg", null);
        MediaFile video = media(user, 12L, MediaType.VIDEO, "video.mp4", "video-preview.webp");
        given(userRepository.findById(1L)).willReturn(Optional.of(user));
        given(tutorialImageProperties.protectedPrefix()).willReturn("tutorial/");
        given(mediaFileRepository.findAllByUploaderExcludingFileUrlPrefix(any(), any(), any()))
                .willReturn(new PageImpl<>(List.of(photo, legacy, video)));
        given(mediaFileRepository.findById(10L)).willReturn(Optional.of(photo));
        given(imageStorageService.generatePresignedGetUrl(any()))
                .willAnswer(call -> "signed/" + call.getArgument(0));

        assertThat(mediaService.getMyMediaList(1L, 0))
                .extracting("mediaId", "fileKey", "viewUrl")
                .containsExactly(
                        tuple(10L, "original.jpg", "signed/preview.webp"),
                        tuple(11L, "legacy.jpg", "signed/legacy.jpg"),
                        tuple(12L, "video.mp4", "signed/video.mp4"));
        assertThat(mediaService.getMediaDetail(1L, 10L).getViewUrl()).isEqualTo("signed/original.jpg");
    }

    private MediaFile media(User user, long id, MediaType type, String fileKey, String thumbnailKey) {
        MediaObject object = MediaObject.builder().fileKey(fileKey).build();
        object.assignThumbnail(thumbnailKey);
        MediaFile media = MediaFile.builder().uploader(user).mediaObject(object).mediaType(type).fileUrl(fileKey).build();
        ReflectionTestUtils.setField(media, "id", id);
        return media;
    }

    @Test
    void excludesTutorialWorkspaceImageFromPersonalMediaList() {
        User user = User.builder().nickname("owner").build();
        ReflectionTestUtils.setField(user, "id", 1L);
        given(userRepository.findById(1L)).willReturn(Optional.of(user));
        given(tutorialImageProperties.protectedPrefix()).willReturn("tutorial/");
        given(mediaFileRepository.findAllByUploaderExcludingFileUrlPrefix(any(), any(), any()))
                .willReturn(Page.empty());

        assertThat(mediaService.getMyMediaList(1L, 0)).isEmpty();

        verify(mediaFileRepository).findAllByUploaderExcludingFileUrlPrefix(
                user,
                "tutorial/",
                PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt"))
        );
    }
}
