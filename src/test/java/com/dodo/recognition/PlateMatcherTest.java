package com.dodo.recognition;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.dodo.session.ParkingFixture;
import com.dodo.session.ParkingSession;
import com.dodo.vehicle.PlateNumber;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class PlateMatcherTest extends ParkingFixture {

    private final PlateMatcher matcher = new PlateMatcher();

    @Test
    void exactPlateWinsOverASimilarOne() {
        enter(car("CB1234AB"), NOON);
        ParkingSession exact = enter(car("CB1235AB"), NOON);
        assertMatch(MatchType.EXACT, exact, "CB1235AB");
    }

    @Test
    void misreadPlateMatchesTheClosestCarInside() {
        ParkingSession session = enter(car("CB1234AB"), NOON);
        enter(car("PB9876KK"), NOON);
        assertMatch(MatchType.CLOSEST, session, "C81234AB");
        assertMatch(MatchType.CLOSEST, session, "C81234A8");
    }

    @Test
    void operatorDecidesWhenNothingIsCloseEnough() {
        enter(car("CB1234AB"), NOON);
        assertEquals(PlateMatch.none(), match("C81284A8"));
    }

    @Test
    void operatorDecidesOnATie() {
        enter(car("CB1234AB"), NOON);
        enter(car("CB1235AB"), NOON);
        assertEquals(PlateMatch.none(), match("CB1236AB"));
    }

    private void assertMatch(MatchType type, ParkingSession session, String read) {
        assertEquals(new PlateMatch(type, Optional.of(session)), match(read));
    }

    private PlateMatch match(String read) {
        return matcher.match(new PlateNumber(read), sessions.openSessions());
    }
}
