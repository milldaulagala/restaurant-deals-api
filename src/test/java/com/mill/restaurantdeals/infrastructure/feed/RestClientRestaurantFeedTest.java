package com.mill.restaurantdeals.infrastructure.feed;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.mill.restaurantdeals.api.RestaurantDealsController;
import com.mill.restaurantdeals.application.RestaurantDealsService;
import com.mill.restaurantdeals.application.feed.RestaurantFeedInvalidException;
import com.mill.restaurantdeals.application.feed.RestaurantFeedUnavailableException;
import com.mill.restaurantdeals.domain.Restaurant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.client.RestClient;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RestClientRestaurantFeedTest {
    private static final URI FEED_URL = URI.create("https://feed.example/restaurant-deals.json");

    private MockRestServiceServer server;
    private RestClientRestaurantFeed feed;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        feed = new RestClientRestaurantFeed(builder.build(), FEED_URL, new ObjectMapper());
    }

    @Test
    void mapsBothDealTimeFormatsAndPreservesMissingDealHours() {
        server.expect(requestTo(FEED_URL))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        new ClassPathResource("fixtures/restaurant-feed.json"), MediaType.APPLICATION_JSON));

        var restaurants = feed.fetchRestaurants();

        assertThat(restaurants).hasSize(6);
        assertThat(restaurants.stream().flatMap(restaurant -> restaurant.deals().stream()).toList())
                .hasSize(11);

        Restaurant masala = findRestaurant(restaurants, "Masala Kitchen");
        assertThat(masala.suburb()).isEqualTo("Lower East");
        assertThat(masala.deals().getFirst().open()).isEqualTo("3:00pm");
        assertThat(masala.deals().getFirst().close()).isEqualTo("9:00pm");
        assertThat(masala.deals().getFirst().discount()).isEqualTo("50");
        assertThat(masala.deals().get(1).open()).isNull();
        assertThat(masala.deals().get(1).close()).isNull();

        Restaurant kekou = findRestaurant(restaurants, "Kekou");
        assertThat(kekou.deals().getFirst().open()).isEqualTo("2:00pm");
        assertThat(kekou.deals().getFirst().close()).isEqualTo("9:00pm");
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(ints = {302, 503})
    void reportsAnUnsuccessfulUpstreamStatusAsFeedUnavailable(int status) {
        server.expect(requestTo(FEED_URL))
                .andRespond(withStatus(HttpStatus.valueOf(status)));

        assertThatThrownBy(feed::fetchRestaurants)
                .isInstanceOf(RestaurantFeedUnavailableException.class)
                .hasMessage("Restaurant feed returned HTTP " + status);
        server.verify();
    }

    @Test
    void reportsAnUpstreamTimeoutAsFeedUnavailable() {
        server.expect(requestTo(FEED_URL))
                .andRespond(withException(new SocketTimeoutException("Feed timed out")));

        assertThatThrownBy(feed::fetchRestaurants)
                .isInstanceOf(RestaurantFeedUnavailableException.class)
                .hasMessage("Could not read the restaurant feed");
        server.verify();
    }

    @Test
    void reportsATimeoutAfterTheResponseBodyStartsAsFeedUnavailable() {
        var partialJson = new ByteArrayInputStream("{\"restaurants\":[".getBytes(StandardCharsets.UTF_8));
        var timedOutStream = new InputStream() {
            @Override
            public int read() throws SocketTimeoutException {
                throw new SocketTimeoutException("Feed timed out during download");
            }
        };
        server.expect(requestTo(FEED_URL))
                .andRespond(withStatus(HttpStatus.OK)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(new InputStreamResource(new SequenceInputStream(partialJson, timedOutStream))));

        assertThatThrownBy(feed::fetchRestaurants)
                .isInstanceOf(RestaurantFeedUnavailableException.class)
                .hasRootCauseInstanceOf(SocketTimeoutException.class);
        server.verify();
    }

    @Test
    void rejectsAResponseWithoutARestaurantsArray() {
        server.expect(requestTo(FEED_URL))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(feed::fetchRestaurants)
                .isInstanceOf(RestaurantFeedInvalidException.class)
                .hasMessage("Restaurant feed is missing its restaurants array");
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{",
            "{\"restaurants\":[]} unexpected",
            "{\"restaurants\":[]} {\"restaurants\":[]}"
    })
    void rejectsInvalidJsonIncludingTrailingContent(String body) {
        server.expect(requestTo(FEED_URL))
                .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        assertThatThrownBy(feed::fetchRestaurants)
                .isInstanceOf(RestaurantFeedInvalidException.class)
                .hasMessage("Could not decode the restaurant feed");
        server.verify();
    }

    @Test
    void rejectsAResponseThatIsNotJson() {
        server.expect(requestTo(FEED_URL))
                .andRespond(withSuccess("<html></html>", MediaType.TEXT_HTML));

        assertThatThrownBy(feed::fetchRestaurants)
                .isInstanceOf(RestaurantFeedInvalidException.class)
                .hasMessage("Restaurant feed did not return JSON");
        server.verify();
    }

    @Test
    void rejectsAMalformedContentTypeHeaderAsInvalidFeedData() {
        server.expect(requestTo(FEED_URL))
                .andRespond(withStatus(HttpStatus.OK)
                        .body("{\"restaurants\":[]}")
                        .header(HttpHeaders.CONTENT_TYPE, "json"));

        assertThatThrownBy(feed::fetchRestaurants)
                .isInstanceOf(RestaurantFeedInvalidException.class)
                .hasCauseInstanceOf(InvalidMediaTypeException.class);
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(strings = {"application/json", "application/vnd.restaurant-deals+json"})
    void acceptsTrailingWhitespaceInJson(String contentType) {
        server.expect(requestTo(FEED_URL))
                .andRespond(withSuccess(
                        "{\"restaurants\":[]} \n\t", MediaType.parseMediaType(contentType)));

        assertThat(feed.fetchRestaurants()).isEmpty();
        server.verify();
    }

    @ParameterizedTest
    @CsvSource({
            "/restaurants/0, name, restaurant.name, true",
            "/restaurants/0/deals/0, discount, deal.discount, false"
    })
    void rejectsMissingOrNullRequiredFields(String parentPath, String field, String expectedField, boolean omit)
            throws Exception {
        var mapper = new ObjectMapper();
        var fixture = new ClassPathResource("fixtures/restaurant-feed.json");
        try (var input = fixture.getInputStream()) {
            var body = mapper.readTree(input);
            var parent = (ObjectNode) body.at(parentPath);
            if (omit) {
                parent.remove(field);
            } else {
                parent.putNull(field);
            }
            server.expect(requestTo(FEED_URL))
                    .andRespond(withSuccess(body.toString(), MediaType.APPLICATION_JSON));
        }

        assertThatThrownBy(feed::fetchRestaurants)
                .isInstanceOf(RestaurantFeedInvalidException.class)
                .hasMessage("Restaurant feed is missing required field " + expectedField);
        server.verify();
    }

    @ParameterizedTest
    @CsvSource({"3:00pm, 15:00, 6, 1", "6:00pm, 18:00, 9, 1", "9:00pm, 21:00, 4, 0"})
    void returnsTheSameSavedFeedDealsInBothTimeFormats(
            String time12Hour, String time24Hour, int expectedCount, int expectedVrindavanCount) throws Exception {
        server.expect(ExpectedCount.twice(), requestTo(FEED_URL))
                .andRespond(withSuccess(
                        new ClassPathResource("fixtures/restaurant-feed.json"), MediaType.APPLICATION_JSON));
        var mvc = MockMvcBuilders.standaloneSetup(new RestaurantDealsController(new RestaurantDealsService(feed)))
                .build();

        String expectedResponse = mvc.perform(get("/deals").param("timeOfDay", time24Hour))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deals", hasSize(expectedCount)))
                .andExpect(jsonPath("$.deals[?(@.restaurantName == 'Vrindavan')]", hasSize(expectedVrindavanCount)))
                .andReturn().getResponse().getContentAsString();

        mvc.perform(get("/deals").param("timeOfDay", time12Hour))
                .andExpect(status().isOk())
                .andExpect(content().json(expectedResponse, JsonCompareMode.STRICT));
        server.verify();
    }

    @Test
    void returnsThePeakTimeFromTheSavedFeed() throws Exception {
        server.expect(requestTo(FEED_URL))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        new ClassPathResource("fixtures/restaurant-feed.json"), MediaType.APPLICATION_JSON));
        var mvc = MockMvcBuilders.standaloneSetup(new RestaurantDealsController(new RestaurantDealsService(feed)))
                .build();

        mvc.perform(get("/deals/peak"))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"peakTimeStart":"17:00","peakTimeEnd":"21:00"}
                        """, JsonCompareMode.STRICT));
        server.verify();
    }

    private static Restaurant findRestaurant(List<Restaurant> restaurants, String name) {
        return restaurants.stream()
                .filter(restaurant -> restaurant.name().equals(name))
                .findFirst()
                .orElseThrow();
    }
}
