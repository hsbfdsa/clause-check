package com.seungbeom.clause_check.member;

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
}
