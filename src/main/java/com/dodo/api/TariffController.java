package com.dodo.api;

import com.dodo.common.ConflictException;
import com.dodo.common.NotFoundException;
import com.dodo.lot.ParkingLot;
import com.dodo.lot.ParkingLotRepository;
import com.dodo.tariff.Money;
import com.dodo.tariff.TariffPlan;
import com.dodo.tariff.TariffPlanRepository;
import com.dodo.tariff.TariffType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The prices of a lot. Operators look, administrators change. */
@RestController
@RequestMapping("/api/lots/{lotId}/tariff")
class TariffController {

    private final ParkingLotRepository lots;
    private final TariffPlanRepository tariffs;
    private final Clock clock;

    TariffController(ParkingLotRepository lots, TariffPlanRepository tariffs, Clock clock) {
        this.lots = lots;
        this.tariffs = tariffs;
        this.clock = clock;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public TariffView current(@PathVariable UUID lotId) {
        return TariffView.of(findTariff(lotId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public TariffView create(@PathVariable UUID lotId, @Valid @RequestBody NewTariff request) {
        ParkingLot lot = findLot(lotId);
        if (tariffs.findByLot(lot).isPresent()) {
            throw new ConflictException(lot.name() + " already has a tariff. Schedule a price change instead.");
        }
        return TariffView.of(tariffs.save(new TariffPlan(
                lot, request.name(), request.type(), clock.instant(), new Money(request.rate()))));
    }

    @PostMapping("/changes")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public TariffView scheduleChange(@PathVariable UUID lotId, @Valid @RequestBody PriceChange request) {
        TariffPlan tariff = findTariff(lotId);
        tariff.scheduleChange(request.validFrom(), new Money(request.rate()), clock.instant());
        return TariffView.of(tariff);
    }

    private TariffPlan findTariff(UUID lotId) {
        return tariffs.findByLot(findLot(lotId))
                .orElseThrow(() -> new NotFoundException("Tariff of parking lot", lotId));
    }

    private ParkingLot findLot(UUID lotId) {
        return lots.findById(lotId).orElseThrow(() -> new NotFoundException("Parking lot", lotId));
    }

    record NewTariff(@NotBlank String name, @NotNull TariffType type,
            @NotNull @PositiveOrZero @Digits(integer = 8, fraction = 2) BigDecimal rate) {
    }

    record PriceChange(@NotNull Instant validFrom,
            @NotNull @PositiveOrZero @Digits(integer = 8, fraction = 2) BigDecimal rate) {
    }

    record TariffView(UUID id, String name, TariffType type, List<PriceView> prices) {

        static TariffView of(TariffPlan tariff) {
            return new TariffView(tariff.id(), tariff.name(), tariff.type(), tariff.versions().stream()
                    .map(version -> new PriceView(version.validFrom(), version.rate().amount()))
                    .toList());
        }
    }

    record PriceView(Instant validFrom, BigDecimal rate) {
    }
}
