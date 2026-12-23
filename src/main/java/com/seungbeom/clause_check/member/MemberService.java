package com.seungbeom.clause_check.member;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Service;

@Service
public class MemberService {
    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;

    public MemberService(MemberRepository memberRepository, PasswordEncoder passwordEncoder) {
        this.memberRepository = memberRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public Member join(String email, String name, String rawPassword) {
        if (memberRepository.existsByEmail(email)) {
            throw new DuplicateEmailException("이미 가입된 이메일입니다.");
        }
        String hash = passwordEncoder.encode(rawPassword);
        Member member = new Member(email, name, hash);
        try {
            return memberRepository.save(member);
        } catch (DataIntegrityViolationException e) {
            throw new DuplicateEmailException("이미 가입된 이메일입니다.");
        }
    }

    @Transactional(readOnly = true)
    public Long login(String email, String rawPassword) {
        Member member = memberRepository.findByEmail(email)
                .orElseThrow(() -> new InvalidLoginException("이메일 또는 비밀번호가 올바르지 않습니다."));
        if (!passwordEncoder.matches(rawPassword, member.getPasswordHash())) {
            throw new InvalidLoginException("이메일 또는 비밀번호가 올바르지 않습니다.");
        }
        return member.getId();
    }

    @Transactional(readOnly = true)
    public MemberResponse findMe(Long memberId) {
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new LoginRequiredException("로그인이 필요합니다."));
        return MemberResponse.from(member);
    }
}
