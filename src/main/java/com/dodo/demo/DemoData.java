package com.dodo.demo;

import com.dodo.lot.GeoPoint;
import com.dodo.lot.MapCell;
import com.dodo.lot.ParkingLot;
import com.dodo.lot.ParkingLotRepository;
import com.dodo.lot.ParkingSpot;
import com.dodo.lot.SpotType;
import com.dodo.lot.Zone;
import com.dodo.payment.ExitService;
import com.dodo.reservation.PermanentBilling;
import com.dodo.reservation.PermanentReservation;
import com.dodo.reservation.ReservationBook;
import com.dodo.reservation.TemporaryReservation;
import com.dodo.security.AccountService;
import com.dodo.session.EntryService;
import com.dodo.session.SpotRelease;
import com.dodo.subscription.Subscription;
import com.dodo.subscription.SubscriptionRepository;
import com.dodo.tariff.Money;
import com.dodo.tariff.TariffPlan;
import com.dodo.tariff.TariffPlanRepository;
import com.dodo.tariff.TariffType;
import com.dodo.vehicle.PlateNumber;
import com.dodo.vehicle.UserAccount;
import com.dodo.vehicle.UserRole;
import com.dodo.vehicle.Vehicle;
import com.dodo.vehicle.VehicleRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Fills an empty installation with invented parking lots, people and visits, so there is something to
 * show. Runs only in the demo profile, and only when DEMO_PASSWORD is set.
 */
@Component
@Profile("demo")
@ConditionalOnExpression("!'${dodo.demo.password:}'.isEmpty()")
class DemoData implements ApplicationRunner {

    static final String DRIVER = "driver@dodo.example";
    static final String OPERATOR = "operator@dodo.example";

    private static final Logger LOG = LoggerFactory.getLogger(DemoData.class);
    private static final ZoneId SOFIA = ZoneId.of("Europe/Sofia");
    private static final PlateNumber DRIVERS_CAR = new PlateNumber("CB4417KT");
    private static final PlateNumber DRIVERS_SECOND_CAR = new PlateNumber("CA2090MP");
    private static final List<String> VISITORS = List.of("CB1702HM", "PB3381TC", "CA8846BK", "E5120AP", "CB9073XE",
            "B2264PH", "CO7718CB", "CB3059AT", "TX6402KA", "CA1935OM", "PK8027BC", "CB5561EP", "CT4498HA",
            "OB7130MX", "CB2876PC", "BT9604TB", "CA6317KH", "EB1482CM");

    private final ParkingLotRepository lots;
    private final TariffPlanRepository tariffs;
    private final VehicleRepository vehicles;
    private final SubscriptionRepository subscriptions;
    private final AccountService accounts;
    private final ReservationBook reservations;
    private final EntryService entries;
    private final ExitService exits;
    private final Clock clock;
    private final String password;

    DemoData(ParkingLotRepository lots, TariffPlanRepository tariffs, VehicleRepository vehicles,
            SubscriptionRepository subscriptions, AccountService accounts, ReservationBook reservations,
            EntryService entries, ExitService exits, Clock clock,
            @Value("${dodo.demo.password}") String password) {
        this.lots = lots;
        this.tariffs = tariffs;
        this.vehicles = vehicles;
        this.subscriptions = subscriptions;
        this.accounts = accounts;
        this.reservations = reservations;
        this.entries = entries;
        this.exits = exits;
        this.clock = clock;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments arguments) {
        if (lots.count() > 0) {
            return;
        }
        Instant now = clock.instant();
        ParkingLot center = saveCenter(now);
        ParkingLot park = savePark(now);

        accounts.create("Мария Илиева", OPERATOR, UserRole.OPERATOR, password);
        UserAccount driver = accounts.create("Ана Петрова", DRIVER, UserRole.DRIVER, password);
        registerCar(driver, DRIVERS_CAR);
        registerCar(driver, DRIVERS_SECOND_CAR);
        subscriptions.save(Subscription.monthly(driver, park, park.localDate(now.minus(Duration.ofDays(9))), 3));
        givePermanentSpot(center, now);

        visit(center, DRIVERS_CAR, now.minus(Duration.ofDays(12)), Duration.ofMinutes(135));
        visit(park, DRIVERS_SECOND_CAR, now.minus(Duration.ofDays(6)), Duration.ofHours(9));
        visit(center, DRIVERS_CAR, now.minus(Duration.ofDays(4)), Duration.ofMinutes(50));
        visit(park, DRIVERS_CAR, now.minus(Duration.ofDays(1)), Duration.ofHours(8));

        fill(center, now);
        enter(center, DRIVERS_CAR, SpotType.STANDARD, now.minus(Duration.ofMinutes(72)));
        enter(park, new PlateNumber("CB8150AK"), SpotType.STANDARD, now.minus(Duration.ofHours(3)));
        enter(park, new PlateNumber("PA3627BM"), SpotType.EV, now.minus(Duration.ofMinutes(40)));
        reservations.add(new TemporaryReservation(driver, lastSpot(center, "B"),
                now.plus(Duration.ofHours(26)), now.plus(Duration.ofHours(30))));
        LOG.info("Added demo data. Sign in as {} or {} with DEMO_PASSWORD.", OPERATOR, DRIVER);
    }

    private ParkingLot saveCenter(Instant now) {
        ParkingLot lot = new ParkingLot("Паркинг Център", SOFIA);
        lot.describe(null, "ул. Примерна 1, София");
        lot.locate(new GeoPoint(42.6967, 23.3215));
        addSpots(lot.addZone("A"), 12, SpotType.STANDARD);
        addSpots(lot.addZone("B"), 12, SpotType.STANDARD);
        addSpots(lot.addZone("Зарядни"), 4, SpotType.EV);
        lot.spots().get(6).takeOutOfService();
        arrange(lot, new MapCell(1, 0), """
                .AAAAAAE
                ........
                .AAAAAAE
                .BBBBBBE
                ........
                .BBBBBBE
                """);
        return saveWithPrice(lot, "Почасова", TariffType.HOURLY, "2.00", now);
    }

    private ParkingLot savePark(Instant now) {
        ParkingLot lot = new ParkingLot("Паркинг Парка", SOFIA);
        lot.describe(null, "бул. Примерен 20, София");
        lot.locate(new GeoPoint(42.6871, 23.3372));
        addSpots(lot.addZone("A"), 10, SpotType.STANDARD);
        addSpots(lot.addZone("Зарядни"), 2, SpotType.EV);
        arrange(lot, new MapCell(3, 1), """
                AAAAA.E
                .......
                AAAAA.E
                .......
                """);
        return saveWithPrice(lot, "Дневна", TariffType.DAILY, "8.00", now);
    }

    private ParkingLot saveWithPrice(ParkingLot lot, String tariffName, TariffType type, String rate, Instant now) {
        ParkingLot saved = lots.save(lot);
        tariffs.save(new TariffPlan(saved, tariffName, type, now.minus(Duration.ofDays(60)), Money.of(rate)));
        return saved;
    }

    /** @param drawing the lot from above. Each letter is the next spot of the zone with that beginning */
    private static void arrange(ParkingLot lot, MapCell entrance, String drawing) {
        Map<Character, Iterator<ParkingSpot>> next = Map.of(
                'A', spotsOf(lot, "A"), 'B', spotsOf(lot, "B"), 'E', spotsOf(lot, "Зарядни"));
        List<ParkingLot.Placement> placements = new ArrayList<>();
        List<String> rows = drawing.lines().toList();
        for (int row = 0; row < rows.size(); row++) {
            for (int column = 0; column < rows.get(row).length(); column++) {
                Iterator<ParkingSpot> zone = next.get(rows.get(row).charAt(column));
                if (zone != null) {
                    placements.add(new ParkingLot.Placement(zone.next().id(), new MapCell(row, column)));
                }
            }
        }
        lot.arrange(entrance, placements);
    }

    private static Iterator<ParkingSpot> spotsOf(ParkingLot lot, String zoneName) {
        return lot.spots().stream().filter(spot -> spot.zone().name().equals(zoneName)).iterator();
    }

    private static void addSpots(Zone zone, int count, SpotType type) {
        for (int number = 1; number <= count; number++) {
            zone.addSpot("%02d".formatted(number), type);
        }
    }

    private void registerCar(UserAccount owner, PlateNumber plate) {
        Vehicle car = new Vehicle(plate);
        car.registerOwner(owner);
        vehicles.save(car);
    }

    private void givePermanentSpot(ParkingLot lot, Instant now) {
        UserAccount manager = accounts.create("Георги Стоянов", "manager@dodo.example", UserRole.DRIVER, null);
        reservations.add(new PermanentReservation(manager, lot.spots().getFirst(),
                now.minus(Duration.ofDays(30)), null, PermanentBilling.FREE));
    }

    /** Some of the cars leave again, so the free spots are not all in one place. */
    private void fill(ParkingLot lot, Instant now) {
        for (int i = 0; i < VISITORS.size(); i++) {
            Instant arrival = now.minus(Duration.ofMinutes(400 - 17L * i));
            PlateNumber plate = new PlateNumber(VISITORS.get(i));
            UUID session = enter(lot, plate, i % 7 == 3 ? SpotType.EV : SpotType.STANDARD, arrival);
            if (i % 4 == 1) {
                exits.exit(session, SpotRelease.IMMEDIATELY, now.minus(Duration.ofMinutes(30 + i)));
            }
        }
    }

    private void visit(ParkingLot lot, PlateNumber plate, Instant arrival, Duration stay) {
        exits.exit(enter(lot, plate, SpotType.STANDARD, arrival), SpotRelease.IMMEDIATELY, arrival.plus(stay));
    }

    private UUID enter(ParkingLot lot, PlateNumber plate, SpotType type, Instant arrival) {
        return entries.enter(lot.id(), plate, type, arrival).id();
    }

    private static ParkingSpot lastSpot(ParkingLot lot, String zoneName) {
        return lot.zones().stream()
                .filter(zone -> zone.name().equals(zoneName))
                .findFirst().orElseThrow()
                .spots().getLast();
    }
}
