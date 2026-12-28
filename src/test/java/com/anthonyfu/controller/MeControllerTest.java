package com.anthonyfu.controller;

import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.anthonyfu.model.view.MentorView;
import com.anthonyfu.model.view.OrderView;
import com.anthonyfu.service.CatalogService;
import com.anthonyfu.service.MembershipService;
import com.anthonyfu.support.ControllerTestClient;
import com.anthonyfu.support.TestUsers;

import reactor.core.publisher.Flux;

@ExtendWith(MockitoExtension.class)
@DisplayName("MeController：我的訂閱與課程")
class MeControllerTest {

    @Mock
    private CatalogService catalogService;
    @Mock
    private MembershipService membershipService;

    @InjectMocks
    private MeController meController;

    private static MentorView mentor(long id) {
        return new MentorView(id, null, "專家" + id, "介紹", null, null, null, 3, null, true, 0, 0);
    }

    @Test
    @DisplayName("只列出已訂閱的專家與自己的訂單")
    void overview_returnsOwnData() {
        when(membershipService.subscribedMentorIds(TestUsers.MEMBER)).thenReturn(Flux.just(2L));
        when(catalogService.publishedMentors()).thenReturn(Flux.just(mentor(1), mentor(2)));
        when(membershipService.ordersOf(TestUsers.MEMBER)).thenReturn(
                Flux.just(new OrderView(8L, 1L, "member", "會員", 5L, "K 線入門", "專家2", 1200, "PAID", null, null, null)));

        ControllerTestClient.of(meController, TestUsers.MEMBER).get().uri("/me").exchange()
                .expectStatus().isOk().expectBody()
                .jsonPath("$.mentors.length()").isEqualTo(1)
                .jsonPath("$.mentors[0].id").isEqualTo(2)
                .jsonPath("$.mentors[0].subscribed").isEqualTo(true)
                .jsonPath("$.orders[0].courseTitle").isEqualTo("K 線入門");
    }
}
