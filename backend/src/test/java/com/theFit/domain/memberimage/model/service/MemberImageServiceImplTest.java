package com.theFit.domain.memberimage.model.service;

import com.theFit.domain.memberimage.model.dao.MemberImageDao;
import com.theFit.domain.memberimage.model.dto.*;
import com.theFit.domain.memberimage.storage.MemberImageStorage;

import com.theFit.global.exception.BusinessException;
import com.theFit.global.exception.CommonErrorCode;

import org.junit.jupiter.api.*;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MemberImageServiceImplTest {

    private MemberImageDao dao;
    private MemberImageStorage storage;
    private MemberImageServiceImpl service;

    private static final Long MEMBER_ID = 34L;

    private static final String NEW_KEY =
            "a1b2c3d4-1111-4111-8111-123456789abc.png";

    private static final String OLD_KEY =
            "a1b2c3d4-2222-4222-8222-123456789abc.png";

    @BeforeEach
    void setUp() {

        dao = mock(MemberImageDao.class);
        storage = mock(MemberImageStorage.class);

        service = new MemberImageServiceImpl(
                dao, storage
        );

        TransactionSynchronizationManager
                .initSynchronization();

        when(dao.lockActiveMember(MEMBER_ID))
                .thenReturn(MEMBER_ID);
    }

    @AfterEach
    void tearDown() {

        if (TransactionSynchronizationManager
                .isSynchronizationActive()) {

            TransactionSynchronizationManager
                    .clearSynchronization();
        }
    }

    @Test
    @DisplayName("전신사진 최초 등록 성공")
    void uploadSuccess() {

        MockMultipartFile file = createFile();

        mockStorage(file);

        MemberImage saved =
                createImage(1L, NEW_KEY);

        when(dao.findActiveImage(MEMBER_ID))
                .thenReturn(null, saved);

        when(dao.insertImage(any(MemberImage.class)))
                .thenReturn(1);

        MemberImageResponse response =
                service.upload(MEMBER_ID, file);

        assertEquals(1L, response.imageId());
        assertEquals(MEMBER_ID, response.memberId());
        assertTrue(response.isActive());

        verify(dao).insertImage(
                argThat(image ->
                        MEMBER_ID.equals(image.getMemberId())
                                && NEW_KEY.equals(image.getImageKey())
                )
        );

        verify(dao, never()).deactivateImage(
                anyLong(), anyLong()
        );

        completeTransaction(
                TransactionSynchronization.STATUS_COMMITTED
        );

        verify(storage, never()).delete(NEW_KEY);
    }

    @Test
    @DisplayName("전신사진 교체 시 기존 파일은 커밋 후 삭제")
    void replaceImage() {

        MockMultipartFile file = createFile();

        mockStorage(file);

        MemberImage previous =
                createImage(1L, OLD_KEY);

        MemberImage saved =
                createImage(2L, NEW_KEY);

        when(dao.findActiveImage(MEMBER_ID))
                .thenReturn(previous, saved);

        when(dao.deactivateImage(MEMBER_ID, 1L))
                .thenReturn(1);

        when(dao.insertImage(any(MemberImage.class)))
                .thenReturn(1);

        MemberImageResponse response =
                service.upload(MEMBER_ID, file);

        assertEquals(2L, response.imageId());

        verify(storage, never()).delete(OLD_KEY);

        completeTransaction(
                TransactionSynchronization.STATUS_COMMITTED
        );

        verify(storage).delete(OLD_KEY);
        verify(storage, never()).delete(NEW_KEY);
    }

    @Test
    @DisplayName("DB 저장 실패 시 신규 파일 롤백 정리")
    void rollbackNewImage() {

        MockMultipartFile file = createFile();

        mockStorage(file);

        when(dao.findActiveImage(MEMBER_ID))
                .thenReturn(null);

        when(dao.insertImage(any(MemberImage.class)))
                .thenReturn(0);

        assertThrows(
                BusinessException.class,
                () -> service.upload(MEMBER_ID, file)
        );

        completeTransaction(
                TransactionSynchronization.STATUS_ROLLED_BACK
        );

        verify(storage).delete(NEW_KEY);
    }

    @Test
    @DisplayName("활성 전신사진 조회 성공")
    void getActiveImageSuccess() {

        when(dao.findActiveImage(MEMBER_ID))
                .thenReturn(createImage(1L, NEW_KEY));

        MemberImageResponse response =
                service.getActiveImage(MEMBER_ID);

        assertEquals(1L, response.imageId());
        assertEquals("image/png", response.contentType());

        assertEquals(
                "/api/members/me/images/active/content",
                response.imageUrl()
        );
    }

    @Test
    @DisplayName("활성 사진이 없는 경우 조회 실패")
    void imageNotFound() {

        when(dao.findActiveImage(MEMBER_ID))
                .thenReturn(null);

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.getActiveImage(MEMBER_ID)
        );

        assertEquals(
                CommonErrorCode.NOT_FOUND,
                exception.getErrorCode()
        );
    }

    @Test
    @DisplayName("전신사진 원본 조회 성공")
    void getImageContent() {

        when(dao.findActiveImage(MEMBER_ID))
                .thenReturn(createImage(1L, NEW_KEY));

        byte[] bytes = {1, 2, 3};

        when(storage.read(NEW_KEY))
                .thenReturn(bytes);

        MemberImageContent content =
                service.getActiveImageContent(MEMBER_ID);

        assertArrayEquals(bytes, content.bytes());
        assertEquals("image/png", content.contentType());
    }

    @Test
    @DisplayName("피팅에 연결된 사진 ID가 더 이상 활성 사진이 아니면 다른 사진을 반환하지 않음")
    void getImageContentByIdDoesNotSubstituteCurrentImage() {
        when(dao.findActiveImageById(MEMBER_ID, 99L)).thenReturn(null);

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.getActiveImageContent(MEMBER_ID, 99L)
        );

        assertEquals(CommonErrorCode.NOT_FOUND, exception.getErrorCode());
        verify(storage, never()).read(anyString());
    }

    @Test
    @DisplayName("전신사진 삭제 시 커밋 후 원본 파일 제거")
    void deleteImageSuccess() {

        when(dao.findActiveImage(MEMBER_ID))
                .thenReturn(createImage(1L, NEW_KEY));

        when(dao.deactivateImage(MEMBER_ID, 1L))
                .thenReturn(1);

        service.deleteActiveImage(MEMBER_ID);

        verify(storage, never()).delete(NEW_KEY);

        completeTransaction(
                TransactionSynchronization.STATUS_COMMITTED
        );

        verify(storage).delete(NEW_KEY);
    }

    @Test
    @DisplayName("DB 삭제 실패 시 원본 파일 유지")
    void deleteImageFailure() {

        when(dao.findActiveImage(MEMBER_ID))
                .thenReturn(createImage(1L, NEW_KEY));

        when(dao.deactivateImage(MEMBER_ID, 1L))
                .thenReturn(0);

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.deleteActiveImage(MEMBER_ID)
        );

        assertEquals(
                CommonErrorCode.CONFLICT,
                exception.getErrorCode()
        );

        verifyNoInteractions(storage);
    }

    private void completeTransaction(int status) {

        for (TransactionSynchronization synchronization :
                TransactionSynchronizationManager
                        .getSynchronizations()) {

            if (status ==
                    TransactionSynchronization.STATUS_COMMITTED) {

                synchronization.afterCommit();
            }

            synchronization.afterCompletion(status);
        }
    }

    private void mockStorage(MockMultipartFile file) {

        when(storage.validate(file))
                .thenReturn("image/png");

        when(storage.store(file, "image/png"))
                .thenReturn(NEW_KEY);

        when(storage.safeFilename("photo.png"))
                .thenReturn("photo.png");
    }

    private MockMultipartFile createFile() {

        return new MockMultipartFile(
                "file",
                "photo.png",
                "image/png",
                new byte[]{1, 2, 3}
        );
    }

    private MemberImage createImage(
            Long imageId,
            String imageKey
    ) {

        MemberImage image = new MemberImage();

        image.setImageId(imageId);
        image.setMemberId(MEMBER_ID);
        image.setImageKey(imageKey);
        image.setOriginalFilename("photo.png");
        image.setContentType("image/png");
        image.setFileSize(3L);
        image.setIsActive(true);

        return image;
    }
}
