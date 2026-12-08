package com.theFit.domain.member.model.dao;

import com.theFit.domain.member.model.dto.Member;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class MemberDaoTest {

    @Autowired
    private MemberDao memberDao;

    private Member createMember() {
        Member member = new Member();
        member.setEmail(UUID.randomUUID() + "@example.com");
        member.setPassword("test-password-hash");
        member.setNickname("테스트회원");
        return member;
    }

    @Test
    void insertMember() {
        Member member = createMember();

        int result = memberDao.insertMember(member);

        assertEquals(1, result);
        assertNotNull(member.getMemberId());
    }

    @Test
    void findByEmail() {
        Member member = createMember();
        memberDao.insertMember(member);

        Member found = memberDao.findByEmail(member.getEmail());

        assertNotNull(found);
        assertEquals(member.getMemberId(), found.getMemberId());
        assertEquals("USER", found.getRole());
        assertEquals("ACTIVE", found.getStatus());
    }

    @Test
    void findById() {
        Member member = createMember();
        memberDao.insertMember(member);

        Member found = memberDao.findById(member.getMemberId());

        assertNotNull(found);
        assertEquals(member.getEmail(), found.getEmail());
        assertEquals(member.getNickname(), found.getNickname());
    }

    @Test
    void findByEmailNotFound() {
        Member found = memberDao.findByEmail(
                UUID.randomUUID() + "@example.com"
        );

        assertNull(found);
    }
}