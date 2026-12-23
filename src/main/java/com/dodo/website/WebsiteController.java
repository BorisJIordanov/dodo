package com.dodo.website;

import java.util.List;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Answers everybody, signed in or not, so nothing about a person or a car belongs here. */
@RestController
@RequestMapping("/api/public")
@EnableConfigurationProperties(WebsiteProperties.class)
class WebsiteController {

    private final PublicLots lots;
    private final WebsiteProperties properties;

    WebsiteController(PublicLots lots, WebsiteProperties properties) {
        this.lots = lots;
        this.properties = properties;
    }

    @GetMapping("/lots")
    LotsView lots() {
        return new LotsView(properties.currency().getCurrencyCode(), lots.all());
    }

    record LotsView(String currency, List<PublicLots.PublicLot> lots) {
    }
}
