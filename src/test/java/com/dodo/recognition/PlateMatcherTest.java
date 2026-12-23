package com.dodo.recognition;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.dodo.lot.ParkingLot;
import com.dodo.lot.SpotType;
import com.dodo.lot.Zone;
import com.dodo.session.ParkingSession;
import com.dodo.tariff.Money;
import com.dodo.tariff.TariffPlan;
import com.dodo.tariff.TariffType;
import com.dodo.vehicle.PlateNumber;
import com.dodo.vehicle.Vehicle;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class PlateMatcherTest {

    private static final Instant ENTRY = Instant.parse("2027-01-15T12:00:00Z");

    private final ParkingLot lot = new ParkingLot("Center", ZoneId.of("Europe/Sofia"));
    private final Zone zone = lot.addZone("A");
    private final TariffPlan tariffs = new TariffPlan(lot, "Hourly", TariffType.HOURLY, ENTRY, Money.of("2"));
    private final List<ParkingSession> inside = new ArrayList<>();
    private final PlateMatcher matcher = new PlateMatcher();

    @Test
    void exactPlateWinsOverASimilarOne() {
        park("CB1234AB");
        ParkingSession exact = park("CB1235AB");
        assertMatch(MatchType.EXACT, exact, "CB1235AB");
    }

    @Test
    void misreadPlateMatchesTheClosestCarInside() {
        ParkingSession session = park("CB1234AB");
        park("PB9876KK");
        assertMatch(MatchType.CLOSEST, session, "C81234AB");
        assertMatch(MatchType.CLOSEST, session, "C81234A8");
    }

    @Test
    void operatorDecidesWhenNothingIsCloseEnough() {
        park("CB1234AB");
        assertEquals(PlateMatch.none(), match("C81284A8"));
    }

    @Test
    void operatorDecidesOnATie() {
        park("CB1234AB");
        park("CB1235AB");
        assertEquals(PlateMatch.none(), match("CB1236AB"));
    }

    private ParkingSession park(String plate) {
        ParkingSession session = new ParkingSession(new Vehicle(new PlateNumber(plate)),
                zone.addSpot(plate, SpotType.STANDARD), tariffs.versionAt(ENTRY), false, ENTRY);
        inside.add(session);
        return session;
    }

    private void assertMatch(MatchType type, ParkingSession session, String read) {
        assertEquals(new PlateMatch(type, Optional.of(session)), match(read));
    }

    private PlateMatch match(String read) {
        return matcher.match(new PlateNumber(read), inside);
    }
}
