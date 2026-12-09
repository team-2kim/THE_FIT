package com.theFit.domain.member.model.service;

import com.theFit.domain.member.exception.MemberErrorCode;
import com.theFit.domain.member.model.dao.MemberDao;
import com.theFit.domain.member.model.dto.Member;
import com.theFit.domain.member.model.dto.MemberResponse;
import com.theFit.domain.member.model.dto.SignupRequest;
import com.theFit.global.exception.BusinessException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;

class MemberServiceImplTest {

    private MemberDao memberDao;
    private PasswordEncoder passwordEncoder;
    private MemberService memberService;

    @BeforeEach
    void setUp() {
        memberDao = mock(MemberDao.class);
        passwordEncoder = new BCryptPasswordEncoder();

        memberService = new MemberServiceImpl(
                memberDao,
                passwordEncoder
        );
    }

    @Test
    void signupSuccess() {
        SignupRequest request = new SignupRequest(
                "FIT@example.com",
                "Fit12345!",
                "테스트회원",
                null,
                null
        );

        when(memberDao.insertMember(any(Member.class)))
                .thenAnswer(invocation -> {
                    Member member = invocation.getArgument(0);

                    member.setMemberId(1L);
                    member.setRole("USER");
                    member.setStatus("ACTIVE");

                    when(memberDao.findById(1L))
                            .thenReturn(member);

                    assertNotEquals(
                            request.password(),
                            member.getPassword()
                    );

                    assertTrue(passwordEncoder.matches(
                            request.password(),
                            member.getPassword()
                    ));

                    return 1;
                });

        MemberResponse response = memberService.signup(request);

        assertEquals(1L, response.memberId());
        assertEquals("fit@example.com", response.email());
        assertEquals("테스트회원", response.nickname());
        assertEquals("USER", response.role());
        assertEquals("ACTIVE", response.status());
    }

    @Test
    void duplicateEmail() {
        SignupRequest request = new SignupRequest(
                "fit@example.com",
                "Fit12345!",
                "테스트회원",
                null,
                null
        );

        when(memberDao.findByEmail(request.email()))
                .thenReturn(new Member());

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> memberService.signup(request)
        );

        assertEquals(
                MemberErrorCode.DUPLICATE_EMAIL,
                exception.getErrorCode()
        );

        verify(memberDao, never())
                .insertMember(any(Member.class));
    }

    @Test
    void duplicateEmailDuringInsert() {
        SignupRequest request = new SignupRequest(
                "fit@example.com",
                "Fit12345!",
                "테스트회원",
                null,
                null
        );

        when(memberDao.insertMember(any(Member.class)))
                .thenThrow(new DuplicateKeyException(
                        "Duplicate entry for key 'members.email'"
                ));

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> memberService.signup(request)
        );

        assertEquals(
                MemberErrorCode.DUPLICATE_EMAIL,
                exception.getErrorCode()
        );
    }

    @Test
    void unrelatedIntegrityErrorIsNotDuplicateEmail() {
        SignupRequest request = new SignupRequest(
                "fit@example.com",
                "Fit12345!",
                "테스트회원",
                null,
                null
        );

        when(memberDao.insertMember(any(Member.class)))
                .thenThrow(new DuplicateKeyException(
                        "Duplicate entry for key 'members.PRIMARY'"
                ));

        assertThrows(
                DuplicateKeyException.class,
                () -> memberService.signup(request)
        );
    }
}