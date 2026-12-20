package com.theFit.domain.virtualfitting.exception;

import com.theFit.global.exception.ErrorCode;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum VirtualFittingErrorCode implements ErrorCode {

    MEMBER_IMAGE_NOT_FOUND(
            HttpStatus.NOT_FOUND,
            "MEMBER_IMAGE_NOT_FOUND",
            "등록된 전신사진이 없습니다."
    ),

    SAMPLE_MODEL_NOT_FOUND(
            HttpStatus.NOT_FOUND,
            "SAMPLE_MODEL_NOT_FOUND",
            "체형 샘플 모델 이미지를 찾을 수 없습니다."
    ),

    PRODUCT_NOT_FOUND(
            HttpStatus.NOT_FOUND,
            "PRODUCT_NOT_FOUND",
            "존재하지 않는 상품입니다."
    ),

    PRODUCT_NOT_ON_SALE(
            HttpStatus.CONFLICT,
            "PRODUCT_NOT_ON_SALE",
            "판매 중인 상품만 피팅할 수 있습니다."
    ),

    PRODUCT_OUT_OF_STOCK(
            HttpStatus.CONFLICT,
            "PRODUCT_OUT_OF_STOCK",
            "품절된 상품은 피팅할 수 없습니다."
    ),

    PRODUCT_IMAGE_NOT_FOUND(
            HttpStatus.NOT_FOUND,
            "PRODUCT_IMAGE_NOT_FOUND",
            "상품 이미지를 찾을 수 없습니다."
    ),

    PRODUCT_IMAGE_DOWNLOAD_FAILED(
            HttpStatus.BAD_GATEWAY,
            "PRODUCT_IMAGE_DOWNLOAD_FAILED",
            "상품 이미지를 불러오지 못했습니다."
    ),

    INVALID_GARMENT_COMBINATION(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "INVALID_GARMENT_COMBINATION",
            "선택한 상품 조합은 가상 피팅을 지원하지 않습니다."
    ),

    VIRTUAL_FITTING_NOT_FOUND(
            HttpStatus.NOT_FOUND,
            "VIRTUAL_FITTING_NOT_FOUND",
            "가상 피팅 결과를 찾을 수 없습니다."
    ),

    FITTING_PROCESSING_UNAVAILABLE(
            HttpStatus.SERVICE_UNAVAILABLE,
            "FITTING_PROCESSING_UNAVAILABLE",
            "가상 피팅 작업을 처리할 수 없습니다."
    ),

    VIRTUAL_FITTING_QUEUE_FULL(
            HttpStatus.SERVICE_UNAVAILABLE,
            "VIRTUAL_FITTING_QUEUE_FULL",
            "가상 피팅 처리 대기 요청이 많습니다. 잠시 후 다시 시도해 주세요."
    ),

    FITTING_RESULT_UPLOAD_FAILED(
            HttpStatus.BAD_GATEWAY,
            "FITTING_RESULT_UPLOAD_FAILED",
            "가상 피팅 결과를 저장하지 못했습니다."
    ),

    FITTING_RESULT_URL_FAILED(
            HttpStatus.BAD_GATEWAY,
            "FITTING_RESULT_URL_FAILED",
            "가상 피팅 결과 URL을 생성하지 못했습니다."
    ),

    FITTING_PROCESS_INTERRUPTED(
            HttpStatus.SERVICE_UNAVAILABLE,
            "FITTING_PROCESS_INTERRUPTED",
            "서버 재시작 또는 처리 지연으로 가상 피팅이 중단되었습니다."
    ),

    INVALID_FITTING_IMAGE(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "INVALID_FITTING_IMAGE",
            "가상 피팅에 사용할 수 없는 이미지입니다."
    ),

    FITTING_IMAGE_TOO_LARGE(
            HttpStatus.PAYLOAD_TOO_LARGE,
            "FITTING_IMAGE_TOO_LARGE",
            "이미지 크기는 10MB 이하여야 합니다."
    ),

    UNSUPPORTED_GARMENT_CATEGORY(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "UNSUPPORTED_GARMENT_CATEGORY",
            "가상 피팅을 지원하지 않는 상품입니다."
    ),

    FITTING_STORAGE_NOT_CONFIGURED(
            HttpStatus.INTERNAL_SERVER_ERROR,
            "FITTING_STORAGE_NOT_CONFIGURED",
            "이미지 저장소 설정을 확인해 주세요."
    ),

    INVALID_VIRTUAL_FITTING_REQUEST(
            HttpStatus.BAD_REQUEST,
            "INVALID_VIRTUAL_FITTING_REQUEST",
            "가상 피팅 요청 정보가 올바르지 않습니다."
    ),

    UNSUITABLE_FITTING_IMAGE(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "UNSUITABLE_FITTING_IMAGE",
            "가상 피팅을 처리할 수 없는 이미지입니다."
    ),

    UNSUPPORTED_MEDIA_TYPE(
            HttpStatus.UNSUPPORTED_MEDIA_TYPE,
            "UNSUPPORTED_MEDIA_TYPE",
            "지원하지 않는 이미지 형식입니다."
    ),

    AI_SERVICE_AUTHENTICATION_FAILED(
            HttpStatus.BAD_GATEWAY,
            "AI_SERVICE_AUTHENTICATION_FAILED",
            "가상 피팅 서버 인증에 실패했습니다."
    ),

    AI_SERVICE_FORBIDDEN(
            HttpStatus.BAD_GATEWAY,
            "AI_SERVICE_FORBIDDEN",
            "가상 피팅 서버가 요청을 허용하지 않았습니다."
    ),

    AI_RATE_LIMIT_EXCEEDED(
            HttpStatus.TOO_MANY_REQUESTS,
            "AI_RATE_LIMIT_EXCEEDED",
            "가상 피팅 요청 한도를 초과했습니다."
    ),

    VIRTUAL_FITTING_FAILED(
            HttpStatus.BAD_GATEWAY,
            "VIRTUAL_FITTING_FAILED",
            "가상 착용 이미지 생성에 실패했습니다."
    ),

    VIRTUAL_FITTING_UNAVAILABLE(
            HttpStatus.SERVICE_UNAVAILABLE,
            "VIRTUAL_FITTING_UNAVAILABLE",
            "현재 가상 피팅을 처리할 수 없습니다."
    ),

    VIRTUAL_FITTING_TIMEOUT(
            HttpStatus.GATEWAY_TIMEOUT,
            "VIRTUAL_FITTING_TIMEOUT",
            "가상 피팅 응답 제한시간을 초과했습니다."
    ),

    AI_INVALID_RESPONSE(
            HttpStatus.BAD_GATEWAY,
            "AI_INVALID_RESPONSE",
            "가상 피팅 서버의 응답이 올바르지 않습니다."
    ),

    INVALID_STYLING_REPORT_REQUEST(
            HttpStatus.BAD_REQUEST,
            "INVALID_STYLING_REPORT_REQUEST",
            "스타일링 리포트 요청 정보가 올바르지 않습니다."
    ),

    INVALID_BODY_PROFILE(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "INVALID_BODY_PROFILE",
            "체형 분석 결과가 올바르지 않습니다."
    ),

    INVALID_PRODUCT_DATA(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "INVALID_PRODUCT_DATA",
            "스타일링 리포트 상품 정보가 올바르지 않습니다."
    ),

    STYLING_REPORT_FAILED(
            HttpStatus.BAD_GATEWAY,
            "STYLING_REPORT_FAILED",
            "스타일링 리포트 생성에 실패했습니다."
    ),

    INVALID_GENERATED_REPORT(
            HttpStatus.BAD_GATEWAY,
            "INVALID_GENERATED_REPORT",
            "생성된 스타일링 리포트 응답이 올바르지 않습니다."
    ),

    STYLING_REPORT_UNAVAILABLE(
            HttpStatus.SERVICE_UNAVAILABLE,
            "STYLING_REPORT_UNAVAILABLE",
            "현재 스타일링 리포트를 생성할 수 없습니다."
    ),

    STYLING_REPORT_TIMEOUT(
            HttpStatus.GATEWAY_TIMEOUT,
            "STYLING_REPORT_TIMEOUT",
            "스타일링 리포트 응답 제한시간을 초과했습니다."
    ),

    STYLING_REPORT_NOT_FOUND(
            HttpStatus.NOT_FOUND,
            "STYLING_REPORT_NOT_FOUND",
            "스타일링 리포트를 찾을 수 없습니다."
    ),

    VIRTUAL_FITTING_NOT_COMPLETED(
            HttpStatus.CONFLICT,
            "VIRTUAL_FITTING_NOT_COMPLETED",
            "완료된 가상 피팅에 대해서만 스타일링 리포트를 요청할 수 있습니다."
    ),

    BODY_PROFILE_NOT_FOUND(
            HttpStatus.NOT_FOUND,
            "BODY_PROFILE_NOT_FOUND",
            "회원 체형 프로필을 찾을 수 없습니다."
    ),

    BODY_PROFILE_NOT_READY(
            HttpStatus.CONFLICT,
            "BODY_PROFILE_NOT_READY",
            "체형 분석이 완료된 후 스타일링 리포트를 요청할 수 있습니다."
    ),

    STYLING_REPORT_QUEUE_FULL(
            HttpStatus.SERVICE_UNAVAILABLE,
            "STYLING_REPORT_QUEUE_FULL",
            "스타일링 리포트 처리 대기 요청이 많습니다. 잠시 후 다시 시도해 주세요."
    ),

    FITTING_RESULT_DOWNLOAD_FAILED(
            HttpStatus.BAD_GATEWAY,
            "FITTING_RESULT_DOWNLOAD_FAILED",
            "가상 피팅 결과 이미지를 불러오지 못했습니다."
    ),

    VIRTUAL_FITTING_DELETE_IN_PROGRESS(
            HttpStatus.CONFLICT,
            "VIRTUAL_FITTING_DELETE_IN_PROGRESS",
            "처리 중인 가상 피팅 결과는 삭제할 수 없습니다."
    ),

    STYLING_REPORT_IN_PROGRESS(
            HttpStatus.CONFLICT,
            "STYLING_REPORT_IN_PROGRESS",
            "스타일링 리포트 처리가 완료된 후 피팅 결과를 삭제할 수 있습니다."
    ),

    VIRTUAL_FITTING_SAVE_NOT_COMPLETED(
            HttpStatus.CONFLICT,
            "VIRTUAL_FITTING_SAVE_NOT_COMPLETED",
            "완료된 가상 피팅 결과만 보관함에 저장할 수 있습니다."
    );

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;
}
