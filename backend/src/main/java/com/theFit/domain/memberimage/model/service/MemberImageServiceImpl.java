package com.theFit.domain.memberimage.model.service;

import com.theFit.domain.memberimage.model.dao.MemberImageDao;
import com.theFit.domain.memberimage.model.dto.*;
import com.theFit.domain.memberimage.storage.MemberImageStorage;
import com.theFit.global.exception.BusinessException;
import com.theFit.global.exception.CommonErrorCode;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
@RequiredArgsConstructor
public class MemberImageServiceImpl implements MemberImageService {

    private final MemberImageDao memberImageDao;
    private final MemberImageStorage memberImageStorage;

    @Override
    @Transactional
    public MemberImageResponse upload(
            Long memberId,
            MultipartFile file
    ) {

        // 1. 파일 검증
        String contentType =
                memberImageStorage.validate(file);

        // 2. 회원 행 잠금
        lockActiveMember(memberId);

        // 3. 기존 활성 사진 조회
        MemberImage previous =
                memberImageDao.findActiveImage(memberId);

        // 4. 신규 파일 저장
        String imageKey =
                memberImageStorage.store(file, contentType);

        // DB 롤백 시 신규 파일 삭제
        registerRollbackCleanup(imageKey);

        // 5. 기존 사진 비활성화
        if (previous != null) {

            int updated =
                    memberImageDao.deactivateImage(
                            memberId,
                            previous.getImageId()
                    );

            if (updated != 1) {
                throw new BusinessException(
                        CommonErrorCode.CONFLICT
                );
            }

            // DB 커밋 성공 이후 기존 파일 삭제
            registerAfterCommitCleanup(
                    previous.getImageKey()
            );
        }

        // 6. 신규 이미지 메타데이터 생성
        MemberImage image = new MemberImage();

        image.setMemberId(memberId);
        image.setImageKey(imageKey);
        image.setOriginalFilename(
                memberImageStorage.safeFilename(
                        file.getOriginalFilename()
                )
        );

        image.setContentType(contentType);
        image.setFileSize(file.getSize());
        image.setIsActive(true);

        // 7. DB 저장
        if (memberImageDao.insertImage(image) != 1) {

            throw new BusinessException(
                    CommonErrorCode.INTERNAL_SERVER_ERROR
            );
        }

        // 8. 저장된 사진 재조회
        MemberImage saved =
                memberImageDao.findActiveImage(memberId);

        if (saved == null) {

            throw new BusinessException(
                    CommonErrorCode.INTERNAL_SERVER_ERROR
            );
        }

        return MemberImageResponse.from(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public MemberImageResponse getActiveImage(Long memberId) {

        return MemberImageResponse.from(
                findActiveImage(memberId)
        );
    }

    @Override
    @Transactional
    public MemberImageContent getActiveImageContent(Long memberId) {

        // 사진 교체 및 삭제와의 동시 접근 방지
        lockActiveMember(memberId);

        MemberImage image =
                findActiveImage(memberId);

        return new MemberImageContent(
                memberImageStorage.read(image.getImageKey()),
                image.getContentType()
        );
    }

    @Override
    @Transactional
    public MemberImageContent getActiveImageContent(Long memberId, Long imageId) {
        lockActiveMember(memberId);
        MemberImage image = memberImageDao.findActiveImageById(memberId, imageId);
        if (image == null) {
            throw new BusinessException(CommonErrorCode.NOT_FOUND);
        }
        return new MemberImageContent(
                memberImageStorage.read(image.getImageKey()),
                image.getContentType()
        );
    }

    @Override
    @Transactional
    public void deleteActiveImage(Long memberId) {

        lockActiveMember(memberId);

        MemberImage image =
                findActiveImage(memberId);

        int updated =
                memberImageDao.deactivateImage(
                        memberId,
                        image.getImageId()
                );

        if (updated != 1) {

            throw new BusinessException(
                    CommonErrorCode.CONFLICT
            );
        }

        // DB 삭제 상태 반영 이후 원본 파일 삭제
        registerAfterCommitCleanup(
                image.getImageKey()
        );
    }

    private MemberImage findActiveImage(Long memberId) {

        MemberImage image =
                memberImageDao.findActiveImage(memberId);

        if (image == null) {
            throw new BusinessException(
                    CommonErrorCode.NOT_FOUND
            );
        }

        return image;
    }

    private void lockActiveMember(Long memberId) {

        Long lockedId =
                memberImageDao.lockActiveMember(memberId);

        if (lockedId == null) {

            throw new BusinessException(
                    CommonErrorCode.UNAUTHORIZED
            );
        }
    }

    // DB 트랜잭션 롤백 시 신규 파일 제거
    private void registerRollbackCleanup(String imageKey) {

        TransactionSynchronizationManager
                .registerSynchronization(
                        new TransactionSynchronization() {

                            @Override
                            public void afterCompletion(int status) {

                                if (status != STATUS_COMMITTED) {
                                    cleanupFile(imageKey);
                                }
                            }
                        }
                );
    }

    // DB 트랜잭션 커밋 성공 이후 이전 파일 제거
    private void registerAfterCommitCleanup(String imageKey) {

        TransactionSynchronizationManager
                .registerSynchronization(
                        new TransactionSynchronization() {

                            @Override
                            public void afterCommit() {
                                cleanupFile(imageKey);
                            }
                        }
                );
    }

    private void cleanupFile(String imageKey) {

        try {

            memberImageStorage.delete(imageKey);

        } catch (RuntimeException e) {

            log.error(
                    "Member image cleanup failed: {}",
                    e.getClass().getSimpleName()
            );
        }
    }
}
