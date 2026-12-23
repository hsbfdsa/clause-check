package com.seungbeom.clause_check.member;

import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/members")
public class MemberController {
    private final MemberService memberService;

    public MemberController(MemberService memberService) {
        this.memberService = memberService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Long join(@Valid @RequestBody MemberJoinRequest request) {
        Member member = memberService.join(request.email(), request.name(), request.password());
        return member.getId();
    }

    @PostMapping("/login")
    public void login(@Valid @RequestBody MemberLoginRequest request, HttpSession session) {
        Long memberId = memberService.login(request.email(), request.password());
        session.setAttribute(SessionConst.MEMBER_ID, memberId);
    }

    @GetMapping("/me")
    public MemberResponse me(HttpSession session) {
        Long memberId = (Long) session.getAttribute(SessionConst.MEMBER_ID);
        if (memberId == null) {
            throw new LoginRequiredException("로그인이 필요합니다.");
        }
        return memberService.findMe(memberId);
    }

    @PostMapping("/logout")
    public void logout(HttpSession session) {
        session.invalidate();
    }
}
