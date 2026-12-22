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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
}