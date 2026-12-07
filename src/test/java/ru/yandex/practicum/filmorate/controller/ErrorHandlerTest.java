package ru.yandex.practicum.filmorate.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:error_handler_test;DB_CLOSE_DELAY=-1",
        "spring.sql.init.mode=always"
})
class ErrorHandlerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void shouldReturn409WhenEmailAlreadyExists() throws Exception {
        mockMvc.perform(post("/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createUserJson(
                                "user@test.com", "first"
                        )))
                .andExpect(status().isOk());

        mockMvc.perform(post("/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createUserJson(
                                "user@test.com", "second"
                        )))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value(
                        "Запись с такими данными уже существует"
                ));
    }

    @Test
    void shouldReturn409WhenLoginAlreadyExists() throws Exception {
        mockMvc.perform(post("/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createUserJson(
                                "first@test.com", "user"
                        )))
                .andExpect(status().isOk());

        mockMvc.perform(post("/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createUserJson(
                                "second@test.com", "user"
                        )))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value(
                        "Запись с такими данными уже существует"
                ));
    }

    @Test
    void shouldReturn400WhenEmailIsInvalid() throws Exception {
        mockMvc.perform(post("/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createUserJson(
                                "invalid-email", "user"
                        )))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    void shouldReturn404WhenUpdatingNonexistentUser()
            throws Exception {

        String json = """
                {
                    "id": 999999,
                    "email": "user@test.com",
                    "login": "user",
                    "name": "User",
                    "birthday": "2000-01-01"
                }
                """;

        mockMvc.perform(put("/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").exists());
    }

    private String createUserJson(String email, String login) {
        return """
                {
                    "email": "%s",
                    "login": "%s",
                    "name": "Test User",
                    "birthday": "2000-01-01"
                }
                """.formatted(email, login);
    }
}
