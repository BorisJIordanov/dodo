package com.dodo.chat;

import com.dodo.website.PublicLots;
import com.dodo.website.PublicLots.Price;
import com.dodo.website.PublicLots.PublicLot;
import com.dodo.website.WebsiteProperties;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.Clock;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Puts the public facts about the lots into words. */
@Component
class LotTexts {

    private static final Locale BULGARIAN = Locale.forLanguageTag("bg-BG");
    private static final DateTimeFormatter MOMENT =
            DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", BULGARIAN).withZone(ZoneId.of("Europe/Sofia"));

    private final PublicLots lots;
    private final WebsiteProperties website;
    private final Clock clock;

    LotTexts(PublicLots lots, WebsiteProperties website, Clock clock) {
        this.lots = lots;
        this.website = website;
        this.clock = clock;
    }

    /** Everything at once, for the assistant. */
    String everything() {
        List<PublicLot> all = lots.all();
        String list = all.isEmpty() ? "Още няма добавени паркинги." : all.stream()
                .map(lot -> "- " + withAddress(lot) + ". Свободни: " + spots(lot) + ". Цена: " + price(lot) + ".")
                .collect(Collectors.joining("\n"));
        return "# Паркингите в момента (" + MOMENT.format(clock.instant()) + " българско време)\n\n" + list;
    }

    String freeSpots() {
        return perLot(LotTexts::spots);
    }

    String prices() {
        return perLot(this::price);
    }

    private String perLot(Function<PublicLot, String> text) {
        return lots.all().stream()
                .map(lot -> withAddress(lot) + ": " + text.apply(lot) + ".")
                .collect(Collectors.joining("\n"));
    }

    private static String withAddress(PublicLot lot) {
        return lot.address() == null ? lot.name() : lot.name() + " (" + lot.address() + ")";
    }

    private static String spots(PublicLot lot) {
        String standard = lot.standard().free() + " от " + lot.standard().total() + " обикновени места";
        return lot.ev().total() == 0 ? standard
                : standard + ", " + lot.ev().free() + " от " + lot.ev().total() + " със зарядно";
    }

    private String price(PublicLot lot) {
        Price price = lot.price();
        if (price == null) {
            return "още няма тарифа и не приема коли";
        }
        String now = money(price.rate()) + switch (price.type()) {
            case HOURLY -> " на започнат час";
            case DAILY -> " на започнато денонощие";
            case FLAT_RATE -> " за целия престой";
        };
        return price.nextChange() == null ? now
                : now + ", а от " + MOMENT.format(price.nextChange().from()) + " " + money(price.nextChange().rate());
    }

    private String money(BigDecimal sum) {
        NumberFormat format = NumberFormat.getCurrencyInstance(BULGARIAN);
        format.setCurrency(website.currency());
        return format.format(sum);
    }
}
