package com.theFit.domain.member.model.dto;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;

class MemberResponseTest {

    @Test
    void convertMemberToResponse() {
        // Given
        Member member = new Member();
        member.setMemberId(1L);
        member.setEmail("fit@example.com");
        member.setPassword("hashed-password");
        member.setNickname("테스트회원");
        member.setName("김경연");
        member.setPhone("010-1234-5678");
        member.setRole("USER");
        member.setStatus("ACTIVE");

        // When
        MemberResponse response = MemberResponse.from(member);

        // Then
        assertEquals(1L, response.memberId());
        assertEquals("fit@example.com", response.email());
        assertEquals("테스트회원", response.nickname());
        assertEquals("김경연", response.name());
        assertEquals("010-1234-5678", response.phone());
        assertEquals("USER", response.role());
        assertEquals("ACTIVE", response.status());
    }

    @Test
    void responseDoesNotContainPassword() {
        // Given
        Member member = new Member();
        member.setPassword("hashed-password");

        // When
        MemberResponse response = MemberResponse.from(member);

        JsonMapper mapper = JsonMapper.builder().build();
        String json = mapper.writeValueAsString(response);

        // Then
        assertFalse(mapper.readTree(json).has("password"));
        assertFalse(json.contains("hashed-password"));
    }
}