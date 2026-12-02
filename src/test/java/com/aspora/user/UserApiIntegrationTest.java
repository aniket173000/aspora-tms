package com.aspora.user;

import com.aspora.user.dto.UserResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

// Boots the real app on a random port against the local aspora DB and hits it over HTTP.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class UserApiIntegrationTest {

    @Autowired
    TestRestTemplate http;

    @Test
    void userCrudFlow() {
        String email = "it-" + UUID.randomUUID() + "@test.com";

        ResponseEntity<UserResponse> created = http.postForEntity("/api/users",
                Map.of("name", "Test", "email", email, "phone", "999"), UserResponse.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        String id = created.getBody().id();

        ResponseEntity<String> dup = http.postForEntity("/api/users", Map.of("name", "X", "email", email), String.class);
        assertThat(dup.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        ResponseEntity<String> invalid = http.postForEntity("/api/users", Map.of("name", "", "email", "bad"), String.class);
        assertThat(invalid.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        UserResponse fetched = http.getForObject("/api/users/" + id, UserResponse.class);
        assertThat(fetched.email()).isEqualTo(email);

        UserResponse patched = http.exchange("/api/users/" + id, HttpMethod.PATCH,
                new HttpEntity<>(Map.of("name", "Renamed")), UserResponse.class).getBody();
        assertThat(patched.name()).isEqualTo("Renamed");
        assertThat(patched.phone()).isEqualTo("999");

        ResponseEntity<Void> deleted = http.exchange("/api/users/" + id, HttpMethod.DELETE, null, Void.class);
        assertThat(deleted.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        ResponseEntity<String> gone = http.getForEntity("/api/users/" + id, String.class);
        assertThat(gone.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        System.out.println("404 body: " + gone.getBody());
    }
}
