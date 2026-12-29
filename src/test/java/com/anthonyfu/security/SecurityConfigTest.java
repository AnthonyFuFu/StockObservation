package com.anthonyfu.security;

import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.csrf;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockUser;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.springSecurity;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.reactive.server.WebTestClient;

import com.anthonyfu.support.TestUsers;

/** 啟動完整應用程式（需要 PostgreSQL），確認每一類網址誰可以使用。只送會被擋下或唯讀的請求，不改動資料 */
@SpringBootTest
@DisplayName("SecurityConfig：網址權限")
class SecurityConfigTest {

    @Autowired
    private ApplicationContext context;

    private WebTestClient client;

    @BeforeEach
    void setUp() {
        client = WebTestClient.bindToApplicationContext(context).apply(springSecurity()).configureClient().build();
    }

    @ParameterizedTest(name = "GET {0}")
    @CsvSource({ "/auth/me", "/mentors", "/courses", "/stocks/2330", "/video/list", "/rooms", "/schedules", "/replays", "/courses/1/reviews", "/admin/login" })
    @DisplayName("公開的頁面與查詢不必登入")
    void publicGet_anonymous_isOk(String path) {
        client.get().uri(path).exchange().expectStatus().isOk();
    }

    @ParameterizedTest(name = "{0} {1}")
    @CsvSource({ "GET, /me", "GET, /me/alerts", "PUT, /me/watchlist/2330", "PUT, /courses/1/review", "PUT, /courses/1/lessons/1/completion", "POST, /mentors/1/subscription", "DELETE, /mentors/1/subscription", "POST, /courses/1/order", "POST, /rooms", "POST, /stocks", "DELETE, /stocks/none" })
    @DisplayName("會員與管理功能沒有登入時回 401")
    void protectedUrl_anonymous_isUnauthorized(HttpMethod method, String path) {
        client.mutateWith(csrf()).method(method).uri(path).exchange().expectStatus().isUnauthorized();
    }

    @Test
    @DisplayName("後台沒有登入時導向登入頁")
    void admin_anonymous_redirectsToLogin() {
        client.get().uri("/admin/members").exchange().expectStatus().isFound().expectHeader().valueMatches("Location", ".*/admin/login");
    }

    @ParameterizedTest(name = "{0} {1}")
    @CsvSource({ "GET, /admin", "GET, /admin/members", "GET, /admin/courses", "POST, /admin/schedules", "GET, /video/remote?url=http://localhost", "POST, /rooms", "POST, /stocks", "PUT, /quotes/0", "DELETE, /stocks/none", "POST, /import/none", "POST, /admin/broadcast/room001/whip" })
    @DisplayName("一般會員不能使用後台、開台與資料寫入")
    void adminUrl_member_isForbidden(HttpMethod method, String path) {
        client.mutateWith(csrf()).mutateWith(mockUser(TestUsers.MEMBER)).method(method).uri(path).exchange().expectStatus().isForbidden();
    }

    @ParameterizedTest(name = "{0} {1}")
    @CsvSource({ "GET, /admin/members", "GET, /admin/orders", "GET, /admin/mentors", "GET, /admin/stocks", "GET, /admin/live", "DELETE, /stocks/none" })
    @DisplayName("專家不能管理會員、訂單、其他專家與股票")
    void adminOnlyUrl_mentor_isForbidden(HttpMethod method, String path) {
        client.mutateWith(csrf()).mutateWith(mockUser(TestUsers.MENTOR)).method(method).uri(path).exchange().expectStatus().isForbidden();
    }

    @ParameterizedTest(name = "GET {0}")
    @CsvSource({ "/admin/broadcast", "/admin/schedules", "/admin/replays", "/admin/courses", "/admin/courses/new", "/admin/videos" })
    @DisplayName("專家可以開啟自己的管理頁面，管理員也可以")
    void mentorPages_mentorAndAdmin_areOk(String path) {
        client.mutateWith(mockUser(TestUsers.MENTOR)).get().uri(path).exchange().expectStatus().isOk();
        client.mutateWith(mockUser(TestUsers.ADMIN)).get().uri(path).exchange().expectStatus().isOk();
    }

    @Test
    @DisplayName("寫入請求沒有帶 CSRF Token 時拒絕")
    void write_withoutCsrf_isForbidden() {
        client.mutateWith(mockUser(TestUsers.ADMIN)).delete().uri("/stocks/none").exchange().expectStatus().isForbidden();
    }

    @Test
    @DisplayName("沒有列出的寫入網址一律拒絕")
    void write_unknownUrl_isForbidden() {
        client.mutateWith(csrf()).mutateWith(mockUser(TestUsers.ADMIN)).post().uri("/unknown").exchange().expectStatus().isForbidden();
    }

    @Test
    @DisplayName("回應帶有安全標頭")
    void response_hasSecurityHeaders() {
        client.get().uri("/auth/me").exchange()
                .expectHeader().valueEquals("X-Frame-Options", "DENY")
                .expectHeader().exists("Content-Security-Policy");
    }
}
