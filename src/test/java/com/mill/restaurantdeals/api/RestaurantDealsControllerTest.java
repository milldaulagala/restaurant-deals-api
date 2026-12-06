package com.mill.restaurantdeals.api;

import com.mill.restaurantdeals.application.RestaurantDealsService;
import com.mill.restaurantdeals.application.feed.RestaurantFeed;
import com.mill.restaurantdeals.application.feed.RestaurantFeedUnavailableException;
import com.mill.restaurantdeals.domain.Deal;
import com.mill.restaurantdeals.domain.Restaurant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RestaurantDealsControllerTest {
    private static final String INVALID_TIME_MESSAGE =
            "timeOfDay is required in HH:mm or h:mma format (for example, 15:00 or 3:00pm)";

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = mvcWith(() -> {
            throw new AssertionError("Invalid requests must not fetch the feed");
        });
    }

    private static MockMvc mvcWith(RestaurantFeed feed) {
        return MockMvcBuilders.standaloneSetup(new RestaurantDealsController(new RestaurantDealsService(feed)))
                .setControllerAdvice(new ApiExceptionHandler())
                .build();
    }

    @Test
    void returnsAnExplicitDealBeforeRestaurantOpeningAndMatchesTheResponseContract() throws Exception {
        mvc = mvcWith(() -> List.of(restaurant("6:00pm", "9:00pm",
                deal("active", "5", "3:00pm", "9:00pm"),
                deal("sold-out", "0", "3:00pm", "9:00pm"))));

        mvc.perform(get("/deals").param("timeOfDay", "15:00"))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"deals":[{
                          "restaurantObjectId":"restaurant-1",
                          "restaurantName":"Vrindavan",
                          "restaurantAddress1":"Example Street",
                          "restaurantSuburb":"Example Suburb",
                          "restaurantOpen":"6:00pm",
                          "restaurantClose":"9:00pm",
                          "dealObjectId":"active",
                          "discount":"10",
                          "dineIn":"true",
                          "lightning":"false",
                          "qtyLeft":"5"
                        }]}
                        """, JsonCompareMode.STRICT));
    }

    @ParameterizedTest
    @CsvSource({"17:59, 0", "18:00, 1", "20:59, 1", "21:00, 0"})
    void fallsBackToRestaurantHoursWithAnInclusiveStartAndExclusiveEnd(String time, int count)
            throws Exception {
        mvc = mvcWith(() -> List.of(restaurant("6:00pm", "9:00pm",
                deal("standard", "4", null, null))));

        mvc.perform(get("/deals").param("timeOfDay", time))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deals.length()").value(count));
    }

    @ParameterizedTest
    @CsvSource({
            "3:00pm, , 15:00, 20:59, 21:00",
            ", 10:00pm, 18:00, 21:59, 22:00"
    })
    void fillsInEitherMissingDealTimeForBothEndpoints(
            String dealStart, String dealEnd, String start, String lastMinute, String end) throws Exception {
        mvc = mvcWith(() -> List.of(restaurant("6:00pm", "9:00pm",
                deal("partial-hours", "4", dealStart, dealEnd))));

        mvc.perform(get("/deals").param("timeOfDay", start))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deals[0].dealObjectId").value("partial-hours"));
        mvc.perform(get("/deals").param("timeOfDay", lastMinute))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deals.length()").value(1));
        mvc.perform(get("/deals").param("timeOfDay", end))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deals").isEmpty());
        mvc.perform(get("/deals/peak"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.peakTimeStart").value(start))
                .andExpect(jsonPath("$.peakTimeEnd").value(end));
    }

    @ParameterizedTest
    @CsvSource({"23:30, 1", "00:00, 1", "01:00, 0"})
    void handlesDealWindowsThatCrossMidnight(String time, int count) throws Exception {
        mvc = mvcWith(() -> List.of(restaurant("6:00pm", "9:00pm",
                deal("late", "1", "11:30pm", "1:00am"))));

        mvc.perform(get("/deals").param("timeOfDay", time))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deals.length()").value(count));
    }

    @Test
    void inheritsTheRestaurantClosingTimeForAnOvernightDeal() throws Exception {
        mvc = mvcWith(() -> List.of(restaurant("6:00pm", "1:00am",
                deal("overnight", "1", "11:30pm", null))));

        mvc.perform(get("/deals").param("timeOfDay", "23:29"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deals").isEmpty());
        mvc.perform(get("/deals").param("timeOfDay", "23:30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deals[0].dealObjectId").value("overnight"));
        mvc.perform(get("/deals").param("timeOfDay", "00:59"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deals[0].dealObjectId").value("overnight"));
        mvc.perform(get("/deals").param("timeOfDay", "01:00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deals").isEmpty());
        mvc.perform(get("/deals/peak"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.peakTimeStart").value("23:30"))
                .andExpect(jsonPath("$.peakTimeEnd").value("01:00"));
    }

    @ParameterizedTest
    @CsvSource({"12:00AM, midnight", "12:00pm, noon"})
    void handlesMidnightAndNoonIn12HourFormat(String time, String expectedDealId) throws Exception {
        mvc = mvcWith(() -> List.of(restaurant("11:30am", "12:30am",
                deal("midnight", "1", "11:30pm", "12:30am"),
                deal("noon", "1", "11:30am", "12:30pm"))));

        mvc.perform(get("/deals").param("timeOfDay", time))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deals.length()").value(1))
                .andExpect(jsonPath("$.deals[0].dealObjectId").value(expectedDealId));
    }

    @Test
    void rejectsMissingTimeBeforeFetching() throws Exception {
        mvc.perform(get("/deals"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(INVALID_TIME_MESSAGE));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "6:00", "24:00", "25:00", "15:60", "13:00pm", "3:60pm"})
    void rejectsInvalidTimeBeforeFetching(String time) throws Exception {
        mvc.perform(get("/deals").param("timeOfDay", time))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(INVALID_TIME_MESSAGE));
    }

    @Test
    void returnsServiceUnavailableWhenTheFeedCannotBeRead() throws Exception {
        mvc = mvcWith(() -> {
            throw new RestaurantFeedUnavailableException("Upstream failure");
        });

        mvc.perform(get("/deals").param("timeOfDay", "15:00"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value("Restaurant deal data is temporarily unavailable"));
    }

    @ParameterizedTest
    @CsvSource({"unavailable, 3:00pm", "1, 25:00"})
    void returnsBadGatewayForInvalidQuantityOrProvidedDealTime(String quantity, String dealStart)
            throws Exception {
        mvc = mvcWith(() -> List.of(restaurant("6:00pm", "9:00pm",
                deal("malformed", quantity, dealStart, null))));

        mvc.perform(get("/deals").param("timeOfDay", "18:00"))
                .andExpect(status().isBadGateway())
                .andExpect(content().json("""
                        {"code":"INVALID_UPSTREAM_FEED",
                         "message":"The restaurant deal feed contains invalid data."}
                        """, JsonCompareMode.STRICT));
        mvc.perform(get("/deals/peak"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("INVALID_UPSTREAM_FEED"));
    }

    @Test
    void returnsThePeakWithoutParametersAndIgnoresSoldOutDeals() throws Exception {
        mvc = mvcWith(() -> List.of(restaurant("6:00pm", "9:00pm",
                deal("sold-out", "0", "12:00pm", "8:00pm"),
                deal("early", "3", "5:00pm", "8:00pm"),
                deal("standard", "2", null, null))));

        mvc.perform(get("/deals/peak"))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"peakTimeStart":"18:00","peakTimeEnd":"20:00"}
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void returnsNullTimesWhenThereAreNoAvailableDeals() throws Exception {
        mvc = mvcWith(() -> List.of(restaurant("6:00pm", "9:00pm",
                deal("sold-out", "0", null, null))));

        mvc.perform(get("/deals/peak"))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"peakTimeStart":null,"peakTimeEnd":null}
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void formatsAFullDayPeakWithAnEndOf24Hours() throws Exception {
        mvc = mvcWith(() -> List.of(restaurant("6:00pm", "9:00pm",
                deal("morning", "1", "12:00am", "12:00pm"),
                deal("afternoon", "1", "12:00pm", "12:00am"))));

        mvc.perform(get("/deals/peak"))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"peakTimeStart":"00:00","peakTimeEnd":"24:00"}
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void returnsServiceUnavailableForThePeakWhenTheFeedFails() throws Exception {
        mvc = mvcWith(() -> {
            throw new RestaurantFeedUnavailableException("Upstream failure");
        });

        mvc.perform(get("/deals/peak"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value("Restaurant deal data is temporarily unavailable"));
    }

    private static Restaurant restaurant(String open, String close, Deal... deals) {
        return new Restaurant("restaurant-1", "Vrindavan", "Example Street", "Example Suburb",
                open, close, List.of(deals));
    }

    private static Deal deal(String id, String quantity, String open, String close) {
        return new Deal(id, "10", "true", "false", quantity, open, close);
    }
}
