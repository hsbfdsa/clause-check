package com.seungbeom.clause_check.member;

import com.seungbeom.clause_check.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class MemberApiTest {

    @Autowired MockMvc mockMvc;
    @Autowired MemberRepository memberRepository;

    @BeforeEach
    void setUp() {
        memberRepository.deleteAll();
    }

    @Test
    void 가입_성공하면_201() throws Exception {
        mockMvc.perform(post("/api/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"a@test.com","name":"홍길동","password":"password123"}
                                """))
                .andExpect(status().isCreated());
    }

    @Test
    void 같은_이메일로_가입하면_409() throws Exception {
        mockMvc.perform(post("/api/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"a@test.com","name":"홍길동", "password":"password123"}
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {"email":"a@test.com","name":"홍길동", "password":"password123"}
                            """))
                .andExpect(status().isConflict());
    }

    @Test
    void 이메일_형식이_틀리면_400() throws Exception {
        mockMvc.perform(post("/api/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"not-email","name":"홍길동", "password":"password123"}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 로그인_성공하면_세션에_회원ID가_저장된다() throws Exception {
        mockMvc.perform(post("/api/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {"email":"a@test.com","name":"홍길동","password":"password123"}
                            """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/members/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {"email":"a@test.com","password":"password123"}
                            """))
                .andExpect(status().isOk())
                .andExpect(request().sessionAttribute(SessionConst.MEMBER_ID, notNullValue()));
    }


    @Test
    void 비밀번호가_틀리면_401() throws Exception {
        mockMvc.perform(post("/api/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {"email":"a@test.com","name":"홍길동","password":"password123"}
                            """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/members/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {"email":"a@test.com","password":"wronpass1"}
                            """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("이메일 또는 비밀번호가 올바르지 않습니다."));
    }

    @Test
    void 가입하지_않은_이메일이_401() throws Exception {
        mockMvc.perform(post("/api/members/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"nobody@test.com", "password":"password123"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("이메일 또는 비밀번호가 올바르지 않습니다."));
    }

    @Test
    void 비밀번호가_8자보다_짧으면_400() throws Exception {
        mockMvc.perform(post("/api/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"nobody@test.com", "name":"홍길동", "password":"short12"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("비밀번호는 8자 이상 64자 이하여야 합니다."));

    }
}