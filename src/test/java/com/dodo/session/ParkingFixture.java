package com.dodo.session;

import com.dodo.lot.ParkingLot;
import com.dodo.lot.ParkingSpot;
import com.dodo.lot.SpotType;
import com.dodo.lot.Zone;
import com.dodo.reservation.PermanentBilling;
import com.dodo.reservation.PermanentReservation;
import com.dodo.reservation.ReservationBook;
import com.dodo.subscription.SubscriptionBook;
import com.dodo.tariff.HourlyTariff;
import com.dodo.tariff.Money;
import com.dodo.tariff.Tariff;
import com.dodo.tariff.TariffPlan;
import com.dodo.vehicle.PlateNumber;
import com.dodo.vehicle.UserAccount;
import com.dodo.vehicle.UserRole;
import com.dodo.vehicle.Vehicle;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

/** A small working parking lot: three standard spots at 2.00 per started hour. */
public class ParkingFixture {

    public static final Instant NOON = Instant.parse("2027-01-15T12:00:00Z");

    public final ParkingLot lot = new ParkingLot("Center", ZoneId.of("Europe/Sofia"));
    public final Zone zone = lot.addZone("A");
    public final ParkingSpot spot1 = zone.addSpot("1", SpotType.STANDARD);
    public final ParkingSpot spot2 = zone.addSpot("2", SpotType.STANDARD);
    public final ParkingSpot spot3 = zone.addSpot("3", SpotType.STANDARD);

    public final Tariff hourly = new HourlyTariff(Money.of("2"));
    public final TariffPlan tariffs = new TariffPlan("Hourly", Instant.EPOCH, hourly);
    public final ReservationBook reservations = new ReservationBook();
    public final SubscriptionBook subscriptions = new SubscriptionBook();
    public final SessionRegistry sessions = new SessionRegistry();
    public final CountingBarrier barrier = new CountingBarrier();

    public final EntryService entry =
            new EntryService(lot, reservations, subscriptions, tariffs, sessions, barrier);
    public final RelocationService relocation = new RelocationService(lot, reservations, tariffs);

    public ParkingSession enter(Vehicle vehicle, Instant now) {
        return entry.enter(vehicle, SpotType.STANDARD, now);
    }

    public PermanentReservation givePermanentSpot(UserAccount holder, ParkingSpot spot, PermanentBilling billing) {
        PermanentReservation reservation = new PermanentReservation(holder, spot, Instant.EPOCH, null, billing);
        reservations.add(reservation);
        return reservation;
    }

    public static UserAccount user(String name) {
        return new UserAccount(name, name + "@example.com", UserRole.DRIVER);
    }

    public static Vehicle car(String plate) {
        return new Vehicle(new PlateNumber(plate));
    }

    public static Vehicle carOf(UserAccount owner, String plate) {
        Vehicle vehicle = car(plate);
        vehicle.registerOwner(owner);
        return vehicle;
    }

    public static Instant hours(int hours) {
        return NOON.plus(Duration.ofHours(hours));
    }

    public static final class CountingBarrier implements BarrierController {
        public int entries;
        public int exits;

        @Override
        public void openEntry() {
            entries++;
        }

        @Override
        public void openExit() {
            exits++;
        }
    }
}
