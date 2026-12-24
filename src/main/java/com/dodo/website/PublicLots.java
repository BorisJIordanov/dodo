package com.dodo.website;

import com.dodo.lot.GeoPoint;
import com.dodo.lot.ParkingLot;
import com.dodo.lot.ParkingLotRepository;
import com.dodo.lot.ParkingSpot;
import com.dodo.lot.SpotState;
import com.dodo.lot.SpotType;
import com.dodo.reservation.ReservationBook;
import com.dodo.tariff.TariffPlan;
import com.dodo.tariff.TariffPlanRepository;
import com.dodo.tariff.TariffType;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What anybody may know about the parking lots: where they are, their price and how full they are. */
@Service
public class PublicLots {

    private final ParkingLotRepository lots;
    private final TariffPlanRepository tariffs;
    private final ReservationBook reservations;
    private final Clock clock;

    PublicLots(ParkingLotRepository lots, TariffPlanRepository tariffs, ReservationBook reservations, Clock clock) {
        this.lots = lots;
        this.tariffs = tariffs;
        this.reservations = reservations;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<PublicLot> all() {
        Instant now = clock.instant();
        return lots.findAll().stream()
                .sorted(Comparator.comparing(ParkingLot::name))
                .map(lot -> describe(lot, now))
                .toList();
    }

    private PublicLot describe(ParkingLot lot, Instant now) {
        Set<UUID> held = reservations.heldSpotIds(lot, now);
        List<ParkingSpot> inUse = lot.spots().stream()
                .filter(spot -> spot.state() != SpotState.OUT_OF_SERVICE)
                .toList();
        return new PublicLot(lot.id(), lot.name(), lot.address().orElse(null), lot.location().orElse(null),
                Spots.of(inUse, SpotType.STANDARD, held), Spots.of(inUse, SpotType.EV, held),
                tariffs.findByLot(lot).map(tariff -> Price.at(now, tariff)).orElse(null));
    }

    /**
     * @param location where the entrance is, or null while nobody has said it
     * @param price    null while the lot has no tariff, and then it does not accept cars
     */
    public record PublicLot(UUID id, String name, String address, GeoPoint location, Spots standard, Spots ev, Price price) {
    }

    /** @param free spots that a car without a reservation can take now */
    public record Spots(long free, long total) {

        private static Spots of(List<ParkingSpot> spots, SpotType type, Set<UUID> held) {
            List<ParkingSpot> ofType = spots.stream().filter(spot -> spot.type() == type).toList();
            long free = ofType.stream().filter(spot -> spot.isFree() && !held.contains(spot.id())).count();
            return new Spots(free, ofType.size());
        }
    }

    /** @param nextChange the next announced price, or null */
    public record Price(TariffType type, BigDecimal rate, PriceChange nextChange) {

        private static Price at(Instant now, TariffPlan tariff) {
            PriceChange next = tariff.versions().stream()
                    .filter(version -> version.validFrom().isAfter(now))
                    .findFirst()
                    .map(version -> new PriceChange(version.validFrom(), version.rate().amount()))
                    .orElse(null);
            return new Price(tariff.type(), tariff.versionAt(now).rate().amount(), next);
        }
    }

    public record PriceChange(Instant from, BigDecimal rate) {
    }
}
