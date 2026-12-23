package com.dodo.session;

import com.dodo.PostgresTest;
import com.dodo.lot.ParkingLot;
import com.dodo.lot.ParkingLotRepository;
import com.dodo.lot.ParkingSpot;
import com.dodo.lot.ParkingSpotRepository;
import com.dodo.lot.SpotState;
import com.dodo.lot.SpotType;
import com.dodo.lot.Zone;
import com.dodo.reservation.PermanentBilling;
import com.dodo.reservation.PermanentReservation;
import com.dodo.reservation.Reservation;
import com.dodo.reservation.ReservationBook;
import com.dodo.reservation.ReservationRepository;
import com.dodo.reservation.TemporaryReservation;
import com.dodo.tariff.Money;
import com.dodo.tariff.TariffPlan;
import com.dodo.tariff.TariffPlanRepository;
import com.dodo.tariff.TariffType;
import com.dodo.vehicle.PlateNumber;
import com.dodo.vehicle.UserAccount;
import com.dodo.vehicle.UserAccountRepository;
import com.dodo.vehicle.UserRole;
import com.dodo.vehicle.Vehicle;
import com.dodo.vehicle.VehicleRepository;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/** A small saved parking lot: three standard spots at 2.00 per started hour. */
public abstract class ParkingFixture extends PostgresTest {

    protected static final Instant NOON = Instant.parse("2027-01-15T12:00:00Z");

    protected final ParkingLot lot = new ParkingLot("Center", ZoneId.of("Europe/Sofia"));
    protected final Zone zone = lot.addZone("A");
    protected final ParkingSpot spot1 = zone.addSpot("1", SpotType.STANDARD);
    protected final ParkingSpot spot2 = zone.addSpot("2", SpotType.STANDARD);
    protected final ParkingSpot spot3 = zone.addSpot("3", SpotType.STANDARD);

    @Autowired
    protected TransactionTemplate transaction;
    @Autowired
    protected SessionRepository sessions;
    @Autowired
    protected EntryService entry;
    @Autowired
    protected RelocationService relocation;
    @Autowired
    protected ReservationBook reservations;
    @Autowired
    private ReservationRepository savedReservations;
    @Autowired
    private ParkingLotRepository lots;
    @Autowired
    private ParkingSpotRepository spots;
    @Autowired
    private TariffPlanRepository tariffs;
    @Autowired
    private UserAccountRepository users;
    @Autowired
    private VehicleRepository vehicles;

    @BeforeEach
    void saveTheLot() {
        lots.save(lot);
        tariffs.save(new TariffPlan(lot, "Hourly", TariffType.HOURLY, Instant.EPOCH, Money.of("2")));
    }

    protected ParkingSession enter(PlateNumber plate, Instant now) {
        return entry.enter(lot.id(), plate, SpotType.STANDARD, now);
    }

    protected UserAccount user(String name) {
        return users.save(new UserAccount(name, name + "@example.com", UserRole.DRIVER));
    }

    protected static PlateNumber car(String plate) {
        return new PlateNumber(plate);
    }

    protected PlateNumber carOf(UserAccount owner, String plate) {
        Vehicle vehicle = new Vehicle(car(plate));
        vehicle.registerOwner(owner);
        vehicles.save(vehicle);
        return vehicle.plate();
    }

    protected TemporaryReservation book(UserAccount holder, ParkingSpot spot, Instant start, Instant end) {
        return (TemporaryReservation) reservations.add(new TemporaryReservation(holder, spot, start, end));
    }

    protected void givePermanentSpot(UserAccount holder, ParkingSpot spot, PermanentBilling billing) {
        reservations.add(new PermanentReservation(holder, spot, Instant.EPOCH, null, billing));
    }

    /** Adds a spot, and its zone if the lot does not have it yet. */
    protected ParkingSpot addSpot(String zoneName, String code) {
        return transaction.execute(status -> {
            ParkingLot current = lots.findById(lot.id()).orElseThrow();
            return current.zones().stream()
                    .filter(candidate -> candidate.name().equals(zoneName))
                    .findFirst()
                    .orElseGet(() -> current.addZone(zoneName))
                    .addSpot(code, SpotType.STANDARD);
        });
    }

    protected void changePrice(Instant validFrom, Money rate, Instant now) {
        transaction.executeWithoutResult(
                status -> tariffs.findByLot(lot).orElseThrow().scheduleChange(validFrom, rate, now));
    }

    protected SpotState stateOf(ParkingSpot spot) {
        return spots.findById(spot.id()).orElseThrow().state();
    }

    /** The session as it is in the database now. */
    protected ParkingSession saved(ParkingSession session) {
        return transaction.execute(status -> {
            ParkingSession current = sessions.findById(session.id()).orElseThrow();
            Hibernate.initialize(current.vehicle());
            Hibernate.initialize(current.spot());
            current.tariff();
            return current;
        });
    }

    /** The reservation as it is in the database now. */
    protected Reservation saved(Reservation reservation) {
        return transaction.execute(status -> {
            Reservation current = savedReservations.findById(reservation.id()).orElseThrow();
            Hibernate.initialize(current.spot());
            return current;
        });
    }

    protected static Instant hours(int hours) {
        return NOON.plus(Duration.ofHours(hours));
    }
}
